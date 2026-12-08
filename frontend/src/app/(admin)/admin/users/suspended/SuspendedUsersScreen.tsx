"use client";

import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Avatar, Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { useToast } from "@/shared/ui/Toast";
import { useAdminUsers, useLiftSanction } from "../../_api/adminApi";
import { ReasonSheet } from "../../_components/ReasonSheet";
import { useAdminSession } from "../../_lib/adminSession";
import { downloadCsv } from "../../_lib/csv";
import { sanctionSummary } from "../../_lib/labels";
import { can } from "../../_lib/permissions";
import { oneOf } from "../../_lib/urlParams";
import { useAdminSearch } from "../../_lib/useAdminSearch";
import type { AdminUser, Sanction } from "../../_lib/models";

type Kind = "ALL" | "SUSPENDED" | "BANNED";

const KINDS: { value: Kind; label: string }[] = [
  { value: "ALL", label: "전체" },
  { value: "SUSPENDED", label: "기간 정지" },
  { value: "BANNED", label: "영구 정지" },
];

/** 끝나는 날까지 남은 일수. 하루가 안 남아도 1일 */
export function daysLeft(until: string, now = Date.now()) {
  return Math.max(0, Math.ceil((new Date(until).getTime() - now) / 86_400_000));
}

const blocksOf = (user: AdminUser) => user.sanctions.filter((s) => s.type !== "WARNING");
const latestStart = (user: AdminUser) => Math.max(0, ...blocksOf(user).map((s) => Date.parse(s.startedAt)));
/** 모두 끝나야 풀리므로 가장 늦은 해제 예정. 영구 정지는 맨 뒤 */
const endsAt = (user: AdminUser) => Math.max(0, ...blocksOf(user).map((s) => (s.until ? Date.parse(s.until) : Number.MAX_SAFE_INTEGER)));

/** 지금 이용이 막힌 회원. 경고만 받은 회원은 정상 상태라 빠짐. 스태프에게는 해제 버튼을 숨김 (#502) */
export function SuspendedUsersScreen() {
  const canRevoke = can(useAdminSession()?.role, "SEVERE_SANCTION");
  const { params, setParam } = useAdminSearch();
  const kind = oneOf(params.get("kind"), KINDS.map((k) => k.value), "ALL");
  const setKind = (value: Kind) => setParam("kind", value, "ALL");
  const query = params.get("q") ?? "";
  const setQuery = (value: string) => setParam("q", value);
  const [order, setOrder] = useState<"recent" | "ending">("recent");
  const { data, isPending, isError, error, refetch } = useAdminUsers("", "SANCTIONED");
  const lift = useLiftSanction();
  const toast = useToast();
  const [target, setTarget] = useState<{ user: AdminUser; sanction: Sanction } | null>(null);

  const suspended = (data ?? []).filter((u) => u.status === "SUSPENDED" || u.status === "BANNED");
  const keyword = query.trim().toLowerCase();
  const rows = suspended
    .filter((u) => (kind === "ALL" || u.status === kind) && (!keyword || `${u.nickname} ${u.username}`.toLowerCase().includes(keyword)))
    .sort((a, b) => (order === "recent" ? latestStart(b) - latestStart(a) : endsAt(a) - endsAt(b)));
  const exportRows = () =>
    downloadCsv("정지회원", ["아이디", "이름", "제재", "사유", "시작일", "해제 예정"],
      rows.flatMap((u) => u.sanctions.filter((s) => s.type !== "WARNING").map((s) =>
        [u.username, u.nickname, sanctionSummary(s), s.reason, formatDotDate(s.startedAt), s.until ? formatDotDate(s.until) : "해제 없음"])));
  const count = (value: Kind) => (data ? suspended.filter((u) => value === "ALL" || u.status === value).length : null);

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">정지 회원</h1>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="admin-toolbar">
          <SearchInput value={query} onChange={(e) => setQuery(e.target.value)} placeholder="이름 · 아이디 검색" aria-label="정지 회원 검색" />
          <div className="flex gap-1.5">
            {KINDS.map(({ value, label }) => (
              <Chip key={value} selected={kind === value} onClick={() => setKind(value)}>
                {label} {count(value)}
              </Chip>
            ))}
          </div>
          <select className="ml-auto h-9 rounded-md border border-line bg-bg px-3 text-[13px]" aria-label="정렬" value={order} onChange={(e) => setOrder(e.target.value as typeof order)}>
            <option value="recent">최근 정지순</option>
            <option value="ending">해제 임박순</option>
          </select>
          <Button size="sm" variant="outline" disabled={rows.length === 0} onClick={exportRows}>CSV 내려받기</Button>
        </div>

        {isPending ? (
          <Skeleton className="m-5 h-48" />
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : rows.length === 0 ? (
          <EmptyState title={suspended.length === 0 ? "정지된 회원이 없어요" : "조건에 맞는 회원이 없어요"} />
        ) : (
          <div className="admin-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>회원</th>
                  <th>상태</th>
                  <th>정지 사유</th>
                  <th>시작일</th>
                  <th>해제 예정</th>
                  {canRevoke && <th className="text-right">작업</th>}
                </tr>
              </thead>
              <tbody>
                {rows.map((u) => {
                  // 정지가 겹쳐 있으면 한 줄씩 해제해야 하므로 모두 보여 줌
                  const blocks = u.sanctions.filter((s) => s.type !== "WARNING");
                  return (
                    <tr key={u.id}>
                      <td>
                        <Link href={routes.adminUser(u.id)} className="flex items-center gap-3">
                          <Avatar src={u.profileImageUrl} name={u.nickname} size={32} />
                          <span>
                            <span className="block font-bold">{u.nickname}</span>
                            <span className="block text-ink-faint">@{u.username}</span>
                          </span>
                        </Link>
                      </td>
                      <td>
                        <Badge tone={u.status === "BANNED" ? "danger" : "warning"}>{u.status === "BANNED" ? "영구 정지" : "기간 정지"}</Badge>
                      </td>
                      <td className="max-w-xs break-words">
                        {blocks.length === 0 ? <span className="text-ink-faint">사유 기록 없음</span> : blocks.map((s) => <p key={s.id}>{s.reason}</p>)}
                      </td>
                      <td className="whitespace-nowrap tabular-nums">
                        {blocks.map((s) => <p key={s.id}>{formatDotDate(s.startedAt)}</p>)}
                      </td>
                      <td className="whitespace-nowrap tabular-nums">
                        {blocks.map((s) => (
                          <p key={s.id}>{s.until ? `${formatDotDate(s.until)} (${daysLeft(s.until)}일 남음)` : "해제 없음"}</p>
                        ))}
                      </td>
                      {canRevoke && (
                        <td>
                          <div className="flex flex-col items-end gap-1">
                            {blocks.map((s) => (
                              <Button key={s.id} size="sm" variant="outline" disabled={lift.isPending}
                                aria-label={`${u.nickname} ${sanctionSummary(s)} 해제`}
                                onClick={() => { lift.reset(); setTarget({ user: u, sanction: s }); }}>
                                해제
                              </Button>
                            ))}
                          </div>
                        </td>
                      )}
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </div>

      <ReasonSheet
        open={!!target}
        title={`${target?.user.nickname ?? ""}님 정지 해제`}
        description={target ? `${sanctionSummary(target.sanction)} 이력만 해제해요. 다른 유효한 제재는 유지돼요.` : ""}
        placeholder="해제 사유 (선택)"
        required={false}
        confirmLabel="해제"
        loading={lift.isPending}
        error={lift.isError ? lift.error : null}
        onClose={() => { setTarget(null); lift.reset(); }}
        onConfirm={(reason) => target && lift.mutate(
          { userId: target.user.id, sanctionId: target.sanction.id, reason },
          { onSuccess: () => { toast({ message: "정지를 해제했어요" }); setTarget(null); } },
        )}
      />
    </div>
  );
}
