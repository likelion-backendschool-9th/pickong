"use client";

import Link from "next/link";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { useDebounced } from "@/shared/lib/useDebounced";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Avatar, Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { useAdminUsers } from "../_api/adminApi";
import type { AdminUserFilter } from "../_lib/models";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { sanctionSummary } from "../_lib/labels";
import { canSanction } from "./_lib/sanctionPolicy";
import { useSanctionSheets } from "./_components/useSanctionSheets";

const STATUS = {
  ACTIVE: { label: "정상", tone: "lime" }, SUSPENDED: { label: "정지", tone: "warning" }, BANNED: { label: "영구 정지", tone: "danger" },
  WITHDRAWN_PENDING: { label: "탈퇴 진행 중", tone: "neutral" }, WITHDRAWN: { label: "탈퇴 완료", tone: "neutral" },
} as const;

export function AdminUsersScreen() {
  const { params, setParam } = useAdminSearch();
  const query = params.get("q") ?? "";
  const rawFilter = params.get("filter");
  const filter: AdminUserFilter = rawFilter === "REPORTED" || rawFilter === "SANCTIONED" ? rawFilter : "ALL";
  const q = useDebounced(query.trim());
  const { data, isPending, isError, error, refetch, isPlaceholderData } = useAdminUsers(q, filter);
  const { pending, canRevoke, openSanction, openRevoke, sheets } = useSanctionSheets();
  const busy = pending || isPlaceholderData || q !== query.trim();

  return (
    <div>
      <TopBar title="회원 관리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <div className="admin-panel">
      <div className="admin-toolbar">
        <SearchInput value={query} onChange={(e) => setParam("q", e.target.value)} placeholder="이름 · 아이디 검색" aria-label="사용자 검색" />
        <div className="flex gap-1.5">
          {(
            [
              ["ALL", "전체"],
              ["REPORTED", "신고 받음"],
              ["SANCTIONED", "제재 중"],
            ] as const
          ).map(([v, label]) => (
            <Chip key={v} selected={filter === v} onClick={() => setParam("filter", v, "ALL")}>
              {label}
            </Chip>
          ))}
        </div>
        <p className="ml-auto text-[12px] text-ink-faint">신고 받음은 전체 신고 이력, 제재 중은 경고를 포함한 유효한 제재 기준이에요.</p>
      </div>
      {isPending ? (
        <Skeleton className="m-5 h-48" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : data.length === 0 ? (
        <EmptyState title="해당하는 사용자가 없어요" />
      ) : (
        <div className="admin-scroll">
          <table className="admin-table">
            <thead>
              <tr>
                <th>사용자</th>
                <th>상태</th>
                <th className="text-right">게시물</th>
                <th className="text-right">신고</th>
                <th>유효한 제재</th>
                <th className="text-right">작업</th>
              </tr>
            </thead>
            <tbody>
              {data.map((u) => (
                <tr key={u.id}>
                  <td>
                    <Link href={routes.adminUser(u.id)} className="flex items-center gap-3">
                      <Avatar src={u.profileImageUrl} name={u.nickname} size={36} />
                      <span className="min-w-0">
                        <span className="block text-[14px] font-bold">{u.nickname}</span>
                        <span className="block text-ink-sub">@{u.username}</span>
                      </span>
                    </Link>
                  </td>
                  <td>
                    <span className="flex flex-wrap gap-1">
                      <Badge tone={STATUS[u.status].tone}>{STATUS[u.status].label}</Badge>
                      {u.isCreator === true && <Badge tone="neutral">크리에이터</Badge>}
                    </span>
                    {u.isCreator === null && <span className="mt-1 block text-ink-faint">크리에이터 여부 확인 불가</span>}
                  </td>
                  <td className="text-right tabular-nums">{u.postCount}</td>
                  <td className="text-right tabular-nums">{u.reportCount}</td>
                  <td>
                    {u.sanctions.length === 0 && <span className="text-ink-faint">없음</span>}
                    {u.sanctions.map((active) => (
                      <div key={active.id} className="mb-1 flex items-center gap-2 rounded-lg bg-warning-soft px-3 py-1.5">
                        <p className="min-w-0 flex-1 break-words text-[12px] text-warning">{sanctionSummary(active)} · {active.reason}</p>
                        {canRevoke && (
                          <Button size="sm" variant="outline" disabled={busy} aria-label={`${u.nickname} ${sanctionSummary(active)} 해제`}
                            onClick={() => openRevoke(u, active)}>해제</Button>
                        )}
                      </div>
                    ))}
                  </td>
                  <td className="text-right">
                    <Button size="sm" variant="danger" disabled={busy || !canSanction(u.status, "WARNING")}
                      onClick={() => openSanction(u)}>
                      제재
                    </Button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      </div>
      {sheets}
    </div>
  );
}
