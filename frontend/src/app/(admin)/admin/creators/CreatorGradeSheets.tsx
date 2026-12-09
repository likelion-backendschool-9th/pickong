"use client";

import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { claimSubmit } from "@/shared/lib/claimSubmit";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { Field } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { can, type AdminRole } from "../_lib/permissions";
import { useChangeCreatorGrade, useCreatorGradeAssignment, useCreatorGrades, type CreatorGrade } from "./_api/creatorGradesApi";

const feeLabel = (rate: number) => new Intl.NumberFormat("ko-KR", { style: "percent" }).format(rate);
const fieldClass = "h-10 w-full rounded-md border border-line bg-bg px-3";

export function creatorFeeRate(percent: string) {
  const input = percent.trim();
  return /^\d{1,3}$/.test(input) && Number(input) <= 100 ? Number(input) / 100 : undefined;
}

export function CreatorGradePanel({ role }: { role?: AdminRole }) {
  const grades = useCreatorGrades();
  const [editing, setEditing] = useState<CreatorGrade | "new" | null>(null);
  const canDefine = can(role, "DEFINE_CREATOR_GRADES");

  return <>
    {canDefine && <div className="admin-toolbar">
      <Button size="sm" onClick={() => setEditing("new")}>등급 추가</Button>
    </div>}
    {grades.isPending ? <Skeleton className="m-5 h-32" /> : grades.isError ? (
      <ErrorState message={errorMessage(grades.error)} onRetry={() => grades.refetch()} />
    ) : grades.data.length === 0 ? <EmptyState title="등록된 등급이 없어요" /> : (
      <div className="admin-scroll"><table className="admin-table">
        <thead><tr><th>등급</th><th>수수료</th>{canDefine && <th>관리</th>}</tr></thead>
        <tbody>{grades.data.map((grade) => <tr key={grade.id}>
          <td>{grade.name}</td><td>{feeLabel(grade.feeRate)}</td>
          {canDefine && <td><Button size="sm" variant="outline" onClick={() => setEditing(grade)}>수수료 수정</Button></td>}
        </tr>)}</tbody>
      </table></div>
    )}
    {canDefine && editing && <GradeDefinitionSheet grade={editing === "new" ? undefined : editing} onClose={() => setEditing(null)} />}
  </>;
}

function GradeDefinitionSheet({ grade, onClose }: { grade?: CreatorGrade; onClose: () => void }) {
  const [name, setName] = useState(grade?.name ?? "");
  const [percent, setPercent] = useState(grade ? String(Math.round(grade.feeRate * 100)) : "");
  const [confirming, setConfirming] = useState(false);
  const change = useChangeCreatorGrade();
  const submitting = useRef(false);
  const toast = useToast();
  const feeRate = creatorFeeRate(percent);
  const validName = name.trim().length > 0 && [...name.trim()].length <= 255;
  const valid = feeRate !== undefined && (grade ? feeRate !== grade.feeRate : validName);
  const submit = () => {
    if (feeRate === undefined || !claimSubmit(submitting, confirming && valid && !change.isPending)) return;
    change.mutate(grade ? { gradeId: grade.id, feeRate } : { name: name.trim(), feeRate }, {
      onSuccess: () => { toast({ message: grade ? "수수료를 수정했어요." : "등급을 추가했어요." }); onClose(); },
      onSettled: () => { submitting.current = false; },
    });
  };
  return (
    <BottomSheet open title={grade ? "수수료 수정" : "등급 추가"} onClose={onClose} dismissible={!change.isPending}
      footer={<div className="grid grid-cols-2 gap-2">
        <Button variant="outline" disabled={change.isPending} onClick={() => {
          if (confirming) { change.reset(); setConfirming(false); }
          else onClose();
        }}>{confirming ? "이전" : "취소"}</Button>
        <Button loading={change.isPending} disabled={!valid} onClick={confirming ? submit : () => setConfirming(true)}>
          {confirming ? "저장" : "변경 확인"}
        </Button>
      </div>}>
      {confirming && feeRate !== undefined ? <p><strong>{name.trim()}</strong> 등급의 수수료를 <strong>{feeLabel(feeRate)}</strong>로 저장할까요?</p> : (
        <div className="space-y-3">
          {grade ? <p>{grade.name}</p> : <Field label="등급명" htmlFor="creator-grade-name">
            <input id="creator-grade-name" value={name} maxLength={255} className={fieldClass} onChange={(e) => setName(e.target.value)} />
          </Field>}
          <Field label="수수료 (%)" htmlFor="creator-grade-fee">
            <input id="creator-grade-fee" inputMode="numeric" value={percent} className={fieldClass} onChange={(e) => setPercent(e.target.value)} />
          </Field>
          <p className="text-xs text-ink-sub">0부터 100까지 정수로 입력해 주세요.</p>
        </div>
      )}
      {change.isError && <Notice tone="danger" className="mt-3">{errorMessage(change.error)}</Notice>}
    </BottomSheet>
  );
}

export function CreatorGradeAssignmentSheet({ username, name, onClose }: { username: string; name: string; onClose: () => void }) {
  const grades = useCreatorGrades();
  const assignment = useCreatorGradeAssignment(username);
  const [selected, setSelected] = useState<number | null>(null);
  const [confirming, setConfirming] = useState(false);
  const change = useChangeCreatorGrade();
  const submitting = useRef(false);
  const toast = useToast();
  const current = assignment.data;
  const grade = grades.data?.find((item) => item.id === selected);
  const loading = grades.isPending || assignment.isPending;
  const failed = grades.isError || assignment.isError;
  const valid = !failed && !!grade && current?.value.status === "APPROVED" && grade.id !== current.value.gradeId;
  const submit = () => {
    if (!grade || !current || !claimSubmit(submitting, confirming && valid && !change.isPending)) return;
    change.mutate({ userId: current.userId, gradeId: grade.id }, {
      onSuccess: () => { toast({ message: "크리에이터 등급을 변경했어요." }); onClose(); },
      onSettled: () => { submitting.current = false; },
    });
  };
  return (
    <BottomSheet open title="크리에이터 등급 배정" onClose={onClose} dismissible={!change.isPending}
      footer={<div className="grid grid-cols-2 gap-2">
        <Button variant="outline" disabled={change.isPending} onClick={() => {
          if (confirming) { change.reset(); setConfirming(false); }
          else onClose();
        }}>{confirming ? "이전" : "취소"}</Button>
        <Button loading={change.isPending} disabled={!valid} onClick={confirming ? submit : () => setConfirming(true)}>
          {confirming ? "배정" : "변경 확인"}
        </Button>
      </div>}>
      <p className="mb-3"><strong>{name}</strong> (@{username})</p>
      {failed ? <ErrorState message={errorMessage(grades.error ?? assignment.error)} onRetry={() => {
        if (grades.isError) void grades.refetch();
        if (assignment.isError) void assignment.refetch();
      }} /> : loading ? <Skeleton className="h-16" /> : current?.value.status !== "APPROVED" ? (
        <EmptyState title="현재 등급을 배정할 수 없어요." />
      ) : confirming && grade ? (
        <p><strong>{grade.name}</strong> 등급(수수료 {feeLabel(grade.feeRate)})으로 변경할까요?</p>
      ) : (
        <Field label="등급" htmlFor="creator-grade-assignment">
          <select id="creator-grade-assignment" className={fieldClass} value={selected ?? current.value.gradeId ?? ""}
            onChange={(e) => setSelected(Number(e.target.value))}>
            <option value="" disabled>등급을 선택해 주세요</option>
            {grades.data?.map((item) => <option key={item.id} value={item.id}>{item.name} · {feeLabel(item.feeRate)}</option>)}
          </select>
        </Field>
      )}
      {change.isError && <Notice tone="danger" className="mt-3">{errorMessage(change.error)}</Notice>}
    </BottomSheet>
  );
}
