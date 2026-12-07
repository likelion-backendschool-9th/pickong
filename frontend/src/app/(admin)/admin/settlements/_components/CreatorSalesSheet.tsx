"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { cn } from "@/shared/lib/cn";
import { formatWon } from "@/shared/lib/money";
import { formatDotDate } from "@/shared/lib/date";
import { SettlementPagination } from "@/shared/ui/SettlementPagination";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Chip } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { COMPANY_CELL } from "../../_lib/companyCell";
import { useCreatorSales, type SalesUnit } from "../_api/creatorSalesApi";

type View = SalesUnit | "ALL";

const VIEWS: { value: View; label: string }[] = [
  { value: "DAY", label: "일별" },
  { value: "WEEK", label: "주별" },
  { value: "MONTH", label: "월별" },
  { value: "ALL", label: "건별" },
];

const label = (view: SalesUnit, from: string, to: string) =>
  view === "DAY" ? from : view === "MONTH" ? from.slice(0, 7) : `${from} ~ ${to.slice(5)}`;

/** 정산 화면에서 연 크리에이터의 판매 집계 */
export function CreatorSalesSheet({ creator, onClose }: { creator: { id: string; nickname: string }; onClose: () => void }) {
  const creatorId = creator.id;
  const [view, setView] = useState<View>("MONTH");
  const [page, setPage] = useState(0);
  const [salePage, setSalePage] = useState(0);
  const { data, isPending, isError, error, refetch } = useCreatorSales(creatorId, view === "ALL" ? "MONTH" : view, page, salePage);

  return (
    <BottomSheet open onClose={onClose} title={`${creator.nickname}님 판매 집계`} className="lg:max-w-[760px]">
      <div className="mb-3 flex gap-1.5">
        {VIEWS.map(({ value, label: text }) => (
          <Chip key={value} selected={view === value} onClick={() => { setView(value); setPage(0); setSalePage(0); }}>{text}</Chip>
        ))}
      </div>
      {isPending ? (
        <Skeleton className="h-40" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          <p className="mb-1 text-[12px] text-ink-sub">전체 기간 합계</p>
          <dl className="mb-4 grid grid-cols-2 gap-2 sm:grid-cols-4">
            {([
              ["판매", formatWon(data.total.gross), `${data.total.salesCount}건`],
              ["환불", formatWon(data.total.refund), `${data.total.refundCount}건`],
              ["크리에이터 몫 · 세전", formatWon(data.total.creatorShare), "순 거래액에서 수수료 제외"],
              ["회사 매출", formatWon(data.total.netFee), "환불 수수료 차감"],
            ] as const).map(([name, value, note]) => (
              <div key={name} className="rounded-lg border border-line px-3 py-2">
                <dt className="text-[12px] text-ink-sub">{name}</dt>
                <dd className="text-[16px] font-bold tabular-nums">{value}</dd>
                <dd className="text-[11px] text-ink-faint">{note}</dd>
              </div>
            ))}
          </dl>
          {view === "ALL" && (
            <>
              {data.sales.items.length === 0 && <EmptyState title="판매 내역이 없어요." />}
              <ul className="max-h-72 divide-y divide-line overflow-auto">
                {data.sales.items.map((sale) => (
                  <li key={sale.id} className="flex justify-between gap-2 py-2 text-sm">
                    <span>{sale.collectionTitle} · {formatDotDate(sale.soldAt)}{sale.refunded && " · 환불"}</span>
                    <span className="tabular-nums">{formatWon(sale.amount)} · 수수료 {formatWon(sale.fee)}</span>
                  </li>
                ))}
              </ul>
              <SettlementPagination page={salePage} hasNext={data.sales.hasNext} onChange={setSalePage} label="크리에이터 판매 페이지" />
            </>
          )}
          {view !== "ALL" && (data.rows.length === 0 ? (
            <EmptyState title="판매 내역이 없어요" />
          ) : (
            <div className="max-h-72 overflow-auto">
              <table className="admin-table !min-w-0 [&_td]:!px-3 [&_th]:!px-3">
                <thead>
                  <tr>
                    <th>기간</th>
                    <th className="text-right">판매</th>
                    <th className="text-right">판매액</th>
                    <th className="text-right">환불</th>
                    <th className="text-right">크리에이터 몫</th>
                    <th className={cn("text-right", COMPANY_CELL)}>회사 매출</th>
                  </tr>
                </thead>
                <tbody>
                  {data.rows.map((row) => (
                    <tr key={row.from}>
                      <td className="whitespace-nowrap tabular-nums">{label(view, row.from, row.to)}</td>
                      <td className="text-right tabular-nums">{row.salesCount}건</td>
                      <td className="text-right tabular-nums">{formatWon(row.gross)}</td>
                      <td className="text-right tabular-nums">{formatWon(row.refund)}</td>
                      <td className="text-right tabular-nums">{formatWon(row.creatorShare)}</td>
                      <td className={cn("text-right tabular-nums", COMPANY_CELL)}>{formatWon(row.netFee)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          ))}
          {view !== "ALL" && <SettlementPagination page={page} hasNext={data.hasNext} onChange={setPage} label="크리에이터 판매 집계 페이지" />}
        </>
      )}
    </BottomSheet>
  );
}
