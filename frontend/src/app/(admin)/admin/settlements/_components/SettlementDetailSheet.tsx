"use client";

import { useState } from "react";
import { errorMessage } from "@/shared/api/errors";
import { settlementLabels } from "@/shared/api/settlement";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { SettlementPagination } from "@/shared/ui/SettlementPagination";
import { useSettlementDetail } from "../../_api/adminApi";
import { downloadCsv } from "../../_lib/csv";
import { Warnings } from "./Warnings";

const actions: Record<string, string> = {
  CLOSE: "월 마감", HOLD: "보류", RELEASE: "보류 해제", EXTERNAL_CANCELLATION: "외부 결제 취소",
};

export function SettlementDetailSheet({ id, onClose }: { id: string; onClose: () => void }) {
  const [salePage, setSalePage] = useState(0);
  const [eventPage, setEventPage] = useState(0);
  const { data, isPending, isError, error, refetch } = useSettlementDetail(id, salePage, eventPage);

  return (
    <BottomSheet open onClose={onClose} title="정산 상세" className="lg:max-w-[760px]">
      {isPending ? <Skeleton className="h-40" /> :
        isError ? <ErrorState message={errorMessage(error)} onRetry={() => refetch()} /> : (
          <>
            <p className="text-sm font-bold">{data.creator?.nickname ?? "크리에이터"} · {settlementLabels[data.status]}</p>
            <p className="text-xs text-ink-sub">{data.id} · {formatDotDate(data.periodFrom)} ~ {formatDotDate(data.periodTo)}</p>
            <Warnings warnings={data.warnings} />
            {data.holdReason && <p className="mt-2 text-sm text-danger">보류 사유 · {data.holdReason}</p>}
            {data.paidAt && <p className="mt-2 text-xs text-ink-sub">지급일 · {formatDotDate(data.paidAt)}</p>}
            <dl className="my-3 grid grid-cols-3 gap-2">
              {([["판매액", data.salesAmount], ["수수료", data.fee], ["세전 정산액", data.preTaxAmount]] as const).map(([name, value]) => (
                <div key={name} className="rounded-lg border border-line px-3 py-2">
                  <dt className="text-xs text-ink-sub">{name}</dt>
                  <dd className="text-[15px] font-bold tabular-nums">{formatWon(value)}</dd>
                </div>
              ))}
            </dl>
            {data.accountUnavailable ? <Notice tone="warning">정산 계좌를 조회할 수 없어요.</Notice> :
              data.account ? <p className="mb-3 text-sm">정산 계좌 · {data.account.bank} {data.account.accountNumberMasked} · 변경일 {formatDotDate(data.account.updatedAt)}</p> :
              <p className="mb-3 text-sm text-ink-sub">등록된 정산 계좌가 없어요.</p>}
            <div className="mb-1 flex items-center justify-between">
              <h3 className="text-sm font-bold">연결된 판매 {data.salesCount}건</h3>
              <Button size="sm" variant="outline" disabled={!data.sales.items.length} onClick={() =>
                downloadCsv("정산상세_" + data.id, ["판매 번호", "판매일", "컬렉션", "금액", "수수료", "환불"],
                  data.sales.items.map((sale) => [sale.id, formatDotDate(sale.soldAt), sale.collectionTitle, sale.amount, sale.fee, sale.refunded ? "환불" : ""]))
              }>현재 페이지 CSV</Button>
            </div>
            {data.sales.items.length ? (
              <div className="max-h-60 overflow-auto">
                <table className="admin-table !min-w-0 [&_td]:!px-3 [&_th]:!px-3">
                  <thead><tr><th>판매일</th><th>컬렉션</th><th className="text-right">금액</th><th className="text-right">수수료</th></tr></thead>
                  <tbody>{data.sales.items.map((sale) => (
                    <tr key={sale.id}>
                      <td className="whitespace-nowrap">{formatDotDate(sale.soldAt)}</td>
                      <td>{sale.collectionTitle}{sale.refunded && <span className="ml-1 text-xs text-danger">환불</span>}</td>
                      <td className="text-right tabular-nums">{formatWon(sale.amount)}</td>
                      <td className="text-right tabular-nums">{formatWon(sale.fee)}</td>
                    </tr>
                  ))}</tbody>
                </table>
              </div>
            ) : <EmptyState title="연결된 판매가 없어요." />}
            <SettlementPagination page={salePage} hasNext={data.sales.hasNext} onChange={setSalePage} label="연결된 판매 페이지" />
            <h3 className="mt-4 mb-1 text-sm font-bold">처리 기록</h3>
            {data.events.items.length ? (
              <ul className="space-y-1 text-xs">
                {data.events.items.map((event) => (
                  <li key={event.id} className="flex flex-wrap gap-x-2">
                    <span className="text-ink-faint">{new Date(event.at).toLocaleString("ko-KR", { timeZone: "Asia/Seoul" })}</span>
                    <b>{actions[event.action] ?? event.action}</b>
                    <span className="text-ink-sub">{event.actor === "system" ? "시스템" : event.actor}</span>
                    {event.fromStatus && <span>{event.fromStatus} → {event.toStatus}</span>}
                    {event.note && <span className="text-ink-sub">{event.note}</span>}
                  </li>
                ))}
              </ul>
            ) : <p className="text-xs text-ink-sub">처리 기록이 없어요.</p>}
            <SettlementPagination page={eventPage} hasNext={data.events.hasNext} onChange={setEventPage} label="처리 기록 페이지" />
          </>
        )}
    </BottomSheet>
  );
}
