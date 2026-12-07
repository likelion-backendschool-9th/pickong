"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { Button } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { useAccessLogs } from "../_api/accessApi";
import { AccessLogTable } from "../_components/AccessLogTable";
import { BlockIpSheet } from "../_components/BlockIpSheet";
import { EVENTS } from "../_lib/accessLabels";
import { useAdminSession } from "../_lib/adminSession";
import { can } from "../_lib/permissions";
import { dateOf, pageOf, pageParam } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";

const FIELD = "h-9 rounded-lg border border-line bg-bg px-3 text-[13px]";

/** 관리자 로그인 성공 · 실패 · 로그아웃 기록 (#502). 조건은 URL에 둠 */
export function AccessLogScreen() {
  const role = useAdminSession()?.role;
  const { params, setParam, setParams } = useAdminSearch();
  const filter = {
    event: params.get("event") ?? "", ip: params.get("ip") ?? "", username: params.get("username") ?? "",
    from: dateOf(params.get("from")), to: dateOf(params.get("to")),
  };
  const page = pageOf(params.get("page"));
  const { data, isPending, isError, error, refetch } = useAccessLogs(filter, page);
  const [blocking, setBlocking] = useState<string | null>(null);
  const change = (name: keyof typeof filter, value: string) => setParams([{ name, value }, { name: "page", value: "1", defaultValue: "1" }]);

  return (
    <div className="mx-auto max-w-[1200px] px-8 py-8">
      <h1 className="text-[22px] leading-7 font-bold tracking-[-0.3px]">접속 기록</h1>
      <p className="mt-2 text-[13px] text-ink-sub">
        관리자 로그인 · 실패 · 로그아웃이 IP와 함께 남아요.
        {role === "SUPER_ADMIN" ? " 모든 관리자의 기록을 볼 수 있어요." : " 내 기록과 스태프, 없는 아이디로 시도한 기록을 볼 수 있어요."}
      </p>

      <div className="mt-6 overflow-hidden rounded-lg border border-line bg-bg">
        <div className="flex flex-wrap items-center gap-2 border-b border-line px-5 py-3">
          <select className={FIELD} aria-label="결과" value={filter.event} onChange={(e) => change("event", e.target.value)}>
            <option value="">모든 결과</option>
            {Object.entries(EVENTS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
          </select>
          <input className={FIELD} aria-label="IP" placeholder="IP (정확히)" value={filter.ip} onChange={(e) => change("ip", e.target.value)} />
          <input className={FIELD} aria-label="아이디" placeholder="아이디 (정확히)" value={filter.username} onChange={(e) => change("username", e.target.value)} />
          <input className={FIELD} type="date" aria-label="시작일" value={filter.from} onChange={(e) => change("from", e.target.value)} />
          <span className="text-ink-faint">~</span>
          <input className={FIELD} type="date" aria-label="종료일" value={filter.to} onChange={(e) => change("to", e.target.value)} />
        </div>
        {isPending ? (
          <Skeleton className="m-5 h-48" />
        ) : isError ? (
          <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
        ) : data.items.length === 0 ? (
          <EmptyState title="조건에 맞는 기록이 없어요" />
        ) : (
          <AccessLogTable items={data.items} onBlock={can(role, "MANAGE_IP_BLOCKS") ? setBlocking : undefined} />
        )}
        <div className="flex items-center justify-end gap-3 border-t border-line px-5 py-3 text-[13px]">
          <span className="text-ink-faint tabular-nums">{page + 1}쪽</span>
          <Button size="sm" variant="outline" disabled={page === 0} onClick={() => setParam("page", pageParam(page - 1), "1")}>이전</Button>
          <Button size="sm" variant="outline" disabled={!data?.hasNext} onClick={() => setParam("page", pageParam(page + 1), "1")}>다음</Button>
        </div>
      </div>
      {blocking && <BlockIpSheet initialIp={blocking} onClose={() => setBlocking(null)} />}
    </div>
  );
}
