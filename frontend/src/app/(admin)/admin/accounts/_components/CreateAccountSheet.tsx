"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { RadioMark } from "@/shared/ui/controls";
import { Notice } from "@/shared/ui/display";
import { Field, Input } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { ROLE_LABEL, type AdminRole } from "../../_lib/permissions";
import { useCreateAdminAccount } from "../_api/accountsApi";
import { passwordError, usernameError } from "../_lib/accountForm";

const ROLE_DESC: Record<AdminRole, string> = {
  SUPER_ADMIN: "",
  OPERATOR: "스태프와 회원을 관리하고 분석 · 크리에이터 · 환불을 맡아요",
  STAFF: "회원 경고 · 기간 정지, 콘텐츠 숨김, 신고 · 장소 제보를 맡아요",
};

/** 관리자 · 스태프 계정 만들기. 만들 수 있는 역할만 고를 수 있음 */
export function CreateAccountSheet({ roles, onClose }: { roles: AdminRole[]; onClose: () => void }) {
  const create = useCreateAdminAccount();
  const toast = useToast();
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [role, setRole] = useState<AdminRole>(roles[roles.length - 1]);
  const [touched, setTouched] = useState(false);
  const nameError = usernameError(username);
  const secretError = passwordError(password);
  const submit = () => {
    setTouched(true);
    if (nameError || secretError || create.isPending) return;
    create.mutate({ username: username.trim(), password, role }, {
      onSuccess: () => { toast({ message: `${ROLE_LABEL[role]} ${username.trim()} 계정을 만들었어요` }); onClose(); },
    });
  };
  return (
    <BottomSheet open onClose={onClose} dismissible={!create.isPending} title="계정 만들기"
      footer={
        <div className="grid grid-cols-2 gap-2">
          <Button variant="outline" block disabled={create.isPending} onClick={onClose}>취소</Button>
          <Button block loading={create.isPending} disabled={touched && (!!nameError || !!secretError)} onClick={submit}>만들기</Button>
        </div>
      }
    >
      <fieldset disabled={create.isPending} className="space-y-4">
        <div className="space-y-1" role="radiogroup" aria-label="역할">
          {roles.map((value) => (
            <button key={value} type="button" role="radio" aria-checked={role === value} onClick={() => setRole(value)}
              className="flex w-full items-center gap-3 py-2 text-left">
              <RadioMark checked={role === value} />
              <span>
                <span className="block text-[14px] font-bold">{ROLE_LABEL[value]}</span>
                <span className="block text-[12px] text-ink-sub">{ROLE_DESC[value]}</span>
              </span>
            </button>
          ))}
        </div>
        <Field label="아이디" htmlFor="admin-username" hint="영문 소문자로 시작하는 4~30자. 삭제된 계정의 아이디도 다시 쓸 수 없어요."
          error={touched && nameError}>
          <Input id="admin-username" autoComplete="off" maxLength={30} value={username} onChange={(e) => setUsername(e.target.value)} />
        </Field>
        <Field label="처음 비밀번호" htmlFor="admin-password" hint="8자 이상, 영문과 숫자를 함께. 계정 주인에게 따로 전해 주세요."
          error={touched && secretError}>
          <Input id="admin-password" type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />
        </Field>
      </fieldset>
      {create.isError && <Notice tone="danger" className="mt-3">{errorMessage(create.error)}</Notice>}
    </BottomSheet>
  );
}
