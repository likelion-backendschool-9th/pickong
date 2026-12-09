"use client";

import { useRef, useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { settlementLabels } from "@/shared/api/settlement";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button } from "@/shared/ui/Button";
import { Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { SearchInput } from "@/shared/ui/form";
import { TopBar } from "@/shared/ui/layout";
import { SettlementPagination } from "@/shared/ui/SettlementPagination";
import { useToast } from "@/shared/ui/Toast";
import { useAccruals, useSettlementAction, useSettlements, type Settlement } from "../_api/adminApi";
import { useAdminSession } from "../_lib/adminSession";
import { can } from "../_lib/permissions";
import type { AdminUserSummary } from "../_lib/models";
import { downloadCsv } from "../_lib/csv";
import { oneOf } from "../_lib/urlParams";
import { useAdminSearch } from "../_lib/useAdminSearch";
import { CloseSettlementSheet } from "./_components/CloseSettlementSheet";
import { CreatorButton, type CreatorRef } from "./_components/CreatorButton";
import { CreatorSalesSheet } from "./_components/CreatorSalesSheet";
import { HoldSheet } from "./_components/HoldSheet";
import { SettlementDetailSheet } from "./_components/SettlementDetailSheet";
import { WaitingTable } from "./_components/WaitingTable";
import { Warnings } from "./_components/Warnings";

const TABS = ["SCHEDULED", "WAITING", "DONE"] as const;

export function SettlementsScreen() {
  const { params, setParam, setParams } = useAdminSearch();
  const tab = oneOf(params.get("tab"), TABS, "SCHEDULED");
  const rawPage = Number(params.get("page"));
  const page = Number.isInteger(rawPage) && rawPage >= 0 && rawPage <= 10_000 ? rawPage : 0;
  const q = params.get("q") ?? "";
  const waiting = tab === "WAITING";
  const settlements = useSettlements(tab === "DONE" ? "DONE" : "SCHEDULED", q.trim(), page, !waiting);
  const accruals = useAccruals(page, waiting);
  const current = waiting ? accruals : settlements;
  const rows = settlements.data?.items ?? [];
  const action = useSettlementAction();
  const role = useAdminSession()?.role;
  const canWrite = role === "OPERATOR" || role === "SUPER_ADMIN";
  const toast = useToast();
  const pending = useRef(false);
  const [viewing, setViewing] = useState<CreatorRef | null>(null);
  const [detail, setDetail] = useState<string | null>(null);
  const [holding, setHolding] = useState<Settlement | null>(null);
  const [closing, setClosing] = useState<AdminUserSummary | null>(null);
  const canClose = can(role, "CLOSE_SETTLEMENTS");

  const change = (row: Settlement, reason?: string) => {
    if (!canWrite || pending.current) return;
    pending.current = true;
    action.mutate({ id: row.id, action: reason ? "HOLD" : "RELEASE", reason }, {
      onSuccess: () => {
        setHolding(null);
        toast({ message: reason ? "정산을 보류했어요." : "정산 보류를 해제했어요." });
      },
      onSettled: () => { pending.current = false; },
    });
  };

  return (
    <div>
      <TopBar title="정산 처리" backHref={routes.admin()} className="lg:px-5 lg:[&>button]:hidden" />
      <Notice tone="warning" className="mx-6 mb-4">표시 금액은 세전이에요. 원천징수 기준과 지급 증빙 절차가 확정될 때까지 이체 파일과 지급 처리는 비활성 상태예요.</Notice>
      <div className="admin-panel">
        <div className="admin-tabs">
          <Tabs items={[{ value: "SCHEDULED", label: "마감된 정산" }, { value: "WAITING", label: "미정산 누적" }, { value: "DONE", label: "지급 완료" }]}
            value={tab} onChange={(value) => {
              setParams([{ name: "tab", value, defaultValue: "SCHEDULED" }, { name: "page", value: "" }]);
              if (!pending.current) action.reset();
            }} />
        </div>
        {!waiting && (
          <div className="admin-toolbar">
            <SearchInput value={q} maxLength={100} onChange={(event) =>
              setParams([{ name: "q", value: event.target.value }, { name: "page", value: "" }])
            } placeholder="크리에이터 검색" aria-label="정산 검색" />
            <Button size="sm" variant="outline" disabled={!rows.length} onClick={() =>
              downloadCsv("정산목록", ["번호", "크리에이터", "마감일", "세전 금액", "상태"],
                rows.map((row) => [row.id, row.creator?.nickname, formatDotDate(row.requestedAt), row.preTaxAmount, settlementLabels[row.status]]))
            }>현재 페이지 CSV</Button>
          </div>
        )}
        {!holding && action.isError && <Notice tone="danger" className="m-3">{errorMessage(action.error)}</Notice>}
        {current.isError ? <ErrorState message={errorMessage(current.error)} onRetry={() => current.refetch()} /> :
          current.isPending ? <Skeleton className="m-4 h-40" /> :
          !current.data?.items.length ? <EmptyState title="정산 기록이 없어요." /> :
          waiting ? <WaitingTable rows={accruals.data?.items ?? []} onOpen={setViewing}
            onCloseSettlement={canClose ? setClosing : undefined} /> : (
            <div className="admin-scroll">
              <table className="admin-table">
                <thead><tr><th>크리에이터</th><th>마감일</th><th>정산 대상 기간</th><th className="text-right">판매액</th><th className="text-right">수수료</th><th className="text-right">세전 정산액</th><th>상태</th><th>처리</th></tr></thead>
                <tbody>
                  {rows.map((row) => (
                    <tr key={row.id}>
                      <td><CreatorButton creator={row.creator} onOpen={setViewing} /></td>
                      <td>{formatDotDate(row.requestedAt)}</td>
                      <td>{formatDotDate(row.periodFrom)} ~ {formatDotDate(row.periodTo)}</td>
                      <td className="text-right tabular-nums">{formatWon(row.salesAmount)}</td>
                      <td className="text-right tabular-nums">{formatWon(row.fee)}</td>
                      <td className="text-right font-bold tabular-nums">{formatWon(row.preTaxAmount)}</td>
                      <td>
                        <Badge tone={row.status === "HELD" ? "danger" : row.status === "PAID" ? "lime" : "warning"}>{settlementLabels[row.status]}</Badge>
                        {row.holdReason && <p className="mt-1 text-xs text-ink-sub">{row.holdReason}</p>}
                        <Warnings warnings={row.warnings} />
                      </td>
                      <td>
                        <div className="flex gap-1">
                          <Button size="sm" variant="outline" onClick={() => setDetail(row.id)}>상세</Button>
                          {canWrite && (row.status === "PENDING" || row.status === "CONFIRMED") &&
                            <Button size="sm" variant="outline" disabled={action.isPending} onClick={() => { action.reset(); setHolding(row); }}>보류</Button>}
                          {canWrite && row.releasable &&
                            <Button size="sm" variant="outline" disabled={action.isPending} onClick={() => change(row)}>보류 해제</Button>}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        <SettlementPagination page={page} hasNext={current.data?.hasNext ?? false} onChange={(next) => setParam("page", String(next), "0")} label="정산 목록 페이지" />
      </div>
      {canClose && closing && <CloseSettlementSheet creator={closing} onClose={() => setClosing(null)}
        onComplete={(id) => {
          setClosing(null);
          toast({ message: id ? "정산 마감 내역을 확인했어요." : "이 달에 마감 기준을 충족한 정산이 없어요." });
          if (id) {
            setParams([{ name: "tab", value: "" }, { name: "page", value: "" }, { name: "q", value: "" }]);
            setDetail(id);
          }
        }} />}
      {viewing && <CreatorSalesSheet creator={viewing} onClose={() => setViewing(null)} />}
      {detail && <SettlementDetailSheet id={detail} onClose={() => setDetail(null)} />}
      {holding && <HoldSheet name={holding.creator?.nickname ?? "크리에이터"} loading={action.isPending} error={action.error}
        onClose={() => { action.reset(); setHolding(null); }} onConfirm={(reason) => change(holding, reason)} />}
    </div>
  );
}
