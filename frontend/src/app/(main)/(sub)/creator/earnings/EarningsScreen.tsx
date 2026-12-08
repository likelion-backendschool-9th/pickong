"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { settlementLabels } from "@/shared/api/settlement";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Tabs } from "@/shared/ui/controls";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { TopBar } from "@/shared/ui/layout";
import { SettlementPagination } from "@/shared/ui/SettlementPagination";
import { useCreator, useEarnings } from "../_api/creatorApi";

export function EarningsScreen() {
  const creator = useCreator();
  const approved = creator.data?.status === "APPROVED";
  const [tab, setTab] = useState<"sales" | "settlements">("sales");
  const [salePage, setSalePage] = useState(0);
  const [settlementPage, setSettlementPage] = useState(0);
  const { data, isError, error, refetch } = useEarnings(approved, salePage, settlementPage);

  return (
    <div className="pb-10">
      <TopBar title="수익 내역" backHref={routes.creator()} />
      {creator.isError ? <ErrorState message={errorMessage(creator.error)} onRetry={() => creator.refetch()} /> :
        creator.data && !approved ? <ErrorState message="크리에이터 승인 후 볼 수 있어요." /> :
        isError ? <ErrorState message={errorMessage(error)} onRetry={() => refetch()} /> :
        !data ? <Skeleton className="m-5 h-48" /> : (
          <>
            <section className="mx-5 mt-1 rounded-card bg-soft px-5 py-4">
              <p className="text-[12px] text-ink-sub">다음 마감 대상 누적액 · 세전</p>
              <p className="mt-1 text-[26px] font-bold tabular-nums">{formatWon(data.payout.share)}</p>
              <p className="text-[12px] text-ink-sub">판매 {data.payout.salesCount}건 · {formatWon(data.payout.salesAmount)} · 수수료 {formatWon(data.payout.fee)}</p>
              <p className="mt-2 text-[13px] font-bold">
                매월 1일 마감 · 최소 {formatWon(data.payout.minAmount)}
              </p>
              <p className="text-[12px] text-ink-sub">
                {data.payout.eligible ? "현재 최소 금액을 충족했어요." : "최소 금액 미달분은 다음 달로 이월돼요."}
                {data.payout.pendingShare > 0 && <> 환불 가능 기간 또는 환불 처리로 대기 중인 금액은 {formatWon(data.payout.pendingShare)}이에요.</>}
              </p>
              <p className="mt-2 text-[12px] text-ink-sub">원천징수와 실제 지급 절차는 아직 확정되지 않았어요.</p>
            </section>
            <div className="mt-4 border-b border-line px-5">
              <Tabs items={[{ value: "sales", label: "판매" }, { value: "settlements", label: "정산" }]} value={tab} onChange={setTab} />
            </div>
            {tab === "sales" ? (
              <>
                {data.sales.items.length === 0 && <EmptyState title="판매 내역이 없어요." />}
                <ul className="divide-y divide-line px-5">
                  {data.sales.items.map((sale, index) => (
                    <li key={`${sale.collectionId}-${sale.soldAt}-${index}`} className="flex items-start gap-3 py-3.5">
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-sm font-bold">{sale.collectionTitle}</p>
                        <p className="text-xs text-ink-sub">{formatDotDate(sale.soldAt)}</p>
                        <Badge tone={sale.refunded ? "neutral" : "warning"}>
                          {sale.refunded ? "환불 완료" : sale.refundStatus && sale.refundStatus !== "REJECTED" ? "환불 처리 중" :
                            sale.settlementStatus ? settlementLabels[sale.settlementStatus] : "미정산"}
                        </Badge>
                      </div>
                      <div className="text-right">
                        <p className="text-sm font-bold tabular-nums">{formatWon(sale.net)} · 세전</p>
                        <p className="text-xs text-ink-sub">{formatWon(sale.amount)} · 수수료 {formatWon(sale.fee)}</p>
                      </div>
                    </li>
                  ))}
                </ul>
                <SettlementPagination page={salePage} hasNext={data.sales.hasNext} onChange={setSalePage} label="판매 페이지" />
              </>
            ) : (
              <>
                {data.settlements.items.length === 0 && <EmptyState title="정산 내역이 없어요." />}
                <ul className="divide-y divide-line px-5">
                  {data.settlements.items.map((row, index) => (
                    <li key={`${row.requestedAt}-${row.periodFrom}-${index}`} className="flex items-center gap-3 py-3.5">
                      <div className="min-w-0 flex-1">
                        <p className="text-sm font-bold">{formatDotDate(row.requestedAt)} 마감</p>
                        <p className="text-xs text-ink-sub">{formatDotDate(row.periodFrom)} ~ {formatDotDate(row.periodTo)}</p>
                        <p className="text-xs text-ink-sub">판매 {formatWon(row.salesAmount)} · 수수료 {formatWon(row.fee)}</p>
                        {row.paidAt && <p className="text-xs text-ink-sub">{formatDotDate(row.paidAt)} 지급 완료</p>}
                      </div>
                      <div className="text-right">
                        <p className="text-sm font-bold tabular-nums">{formatWon(row.preTaxAmount)} · 세전</p>
                        <Badge tone={row.status === "PAID" ? "lime" : row.status === "HELD" ? "danger" : "warning"}>{settlementLabels[row.status]}</Badge>
                      </div>
                    </li>
                  ))}
                </ul>
                <SettlementPagination page={settlementPage} hasNext={data.settlements.hasNext} onChange={setSettlementPage} label="정산 페이지" />
              </>
            )}
          </>
        )}
    </div>
  );
}
