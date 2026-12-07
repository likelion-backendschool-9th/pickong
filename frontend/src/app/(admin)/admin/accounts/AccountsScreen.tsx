"use client";

import Link from "next/link";
import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useAdminSession } from "../_lib/adminSession";
import { creatableRoles, ROLE_LABEL } from "../_lib/permissions";
import { oneOf } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { useAdminAccounts } from "./_api/accountsApi";
import { CreateAccountSheet } from "./_components/CreateAccountSheet";
import { countByStatus, dateTime, STATUS_LABEL, STATUS_TABS } from "./_lib/accountForm";

/** 관리자 · 스태프 계정 목록 (#502). 최고 관리자는 모두, 관리자는 본인과 스태프만 보임 */
export function AccountsScreen() {
  const role = useAdminSession()?.role;
  const roles = creatableRoles(role);
  const { params, setParam } = useAdminSearch();
  const status = oneOf(params.get("status"), STATUS_TABS, "ACTIVE");
  const { data, isPending, isError, error, refetch } = useAdminAccounts();
  const [creating, setCreating] = useState(false);
  const counts = countByStatus(data ?? []);
  const shown = (data ?? []).filter((account) => account.status === status);

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">관리자 계정</h1>
          <p className="mt-2 text-[13px] text-ink-sub">
            {role === "SUPER_ADMIN" ? "관리자와 스태프 계정을 만들고 정지 · 삭제할 수 있어요." : "스태프 계정을 만들고 정지 · 삭제할 수 있어요."}
            {" "}계정을 누르면 그 사람이 한 작업을 볼 수 있어요.
          </p>
        </div>
        {roles.length > 0 && <Button onClick={() => setCreating(true)}>계정 만들기</Button>}
      </div>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="flex flex-wrap gap-2 border-b border-line px-5 py-3">
          {STATUS_TABS.map((value) => (
            <Chip key={value} selected={status === value} onClick={() => setParam("status", value, "ACTIVE")}>
              {STATUS_LABEL[value].label} {data ? counts[value] : ""}
            </Chip>
          ))}
        </div>
        {isPending ? (
          <Skeleton className="m-5 h-48" />
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : shown.length === 0 ? (
          <EmptyState title={`${STATUS_LABEL[status].label} 계정이 없어요`} />
        ) : (
          <div className="admin-scroll">
            <table className="admin-table">
              <thead>
                <tr>
                  <th>아이디</th>
                  <th>역할</th>
                  <th>상태</th>
                  <th className="text-right">작업 수</th>
                  <th>마지막 작업</th>
                  <th>마지막 로그인</th>
                  <th>만든 사람</th>
                </tr>
              </thead>
              <tbody>
                {shown.map((account) => (
                  <tr key={account.id}>
                    <td>
                      <Link href={routes.adminAccount(account.id)} className="font-bold hover:underline">{account.username}</Link>
                      {account.self && <Badge tone="neutral" className="ml-2">나</Badge>}
                    </td>
                    <td>{ROLE_LABEL[account.role] ?? account.role}</td>
                    <td>
                      <Badge tone={STATUS_LABEL[account.status].tone}>{STATUS_LABEL[account.status].label}</Badge>
                      {account.statusReason && <span className="mt-1 block max-w-60 truncate text-[12px] text-ink-faint">{account.statusReason}</span>}
                    </td>
                    <td className="text-right tabular-nums">{account.actionCount.toLocaleString()}</td>
                    <td className="whitespace-nowrap tabular-nums">{dateTime(account.lastActionAt)}</td>
                    <td className="whitespace-nowrap tabular-nums">{dateTime(account.lastLoginAt)}</td>
                    <td>{account.createdBy ?? "-"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
      {creating && <CreateAccountSheet roles={roles} onClose={() => setCreating(false)} />}
    </div>
  );
}
