"use client";

import { errorMessage } from "@/shared/api/errors";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { BottomSheet } from "@/shared/ui/BottomSheet";
import { Button } from "@/shared/ui/Button";
import { ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { useSettlementDetail, type SettlementDetail } from "../../_api/adminApi";
import { downloadCsv } from "../../_lib/csv";
import { Warnings } from "./Warnings";

const ACTIONS: Record<SettlementDetail["events"][number]["action"], string> = {
  CLOSE: "월 마감", HOLD: "보류", RELEASE: "보류 해제", FILE_CREATED: "송금 파일 생성",
  FILE_DOWNLOADED: "송금 파일 받음", CANCEL_TRANSFER: "송금 안 함", PAID: "지급 완료",
};

const time = (iso: string) => new Date(iso).toLocaleString("ko-KR", { timeZone: "Asia/Seoul" });

/** 정산 한 건의 금액 근거와 처리 기록 */
export function SettlementDetailSheet({ id, onClose }: { id: string; onClose: () => void }) {
  const { data, isPending, isError, error, refetch } = useSettlementDetail(id);
  // 환불된 판매를 뺀 합이 정산의 판매액, 수수료와 같아야 함
  const counted = data?.sales.filter((s) => !s.refunded) ?? [];
  const matches = !!data && counted.reduce((n, s) => n + s.amount, 0) === data.salesAmount && counted.reduce((n, s) => n + s.fee, 0) === data.fee;

  const exportSales = () => data && downloadCsv(`정산상세_${data.id}`, ["판매 번호", "판매일", "컬렉션", "구매자", "금액", "수수료", "환불"],
    data.sales.map((s) => [s.id, formatDotDate(s.soldAt), s.collectionTitle, s.buyerUsername, s.amount, s.fee, s.refunded ? "환불" : ""]));

  return (
    <BottomSheet open onClose={onClose} title={`${data?.creator?.nickname ?? "정산"} 정산 상세`} className="lg:max-w-[760px]">
      {isPending ? (
        <Skeleton className="h-40" />
      ) : isError ? (
        <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />
      ) : (
        <>
          <p className="text-[12px] text-ink-sub">
            {data.id}, {formatDotDate(data.periodFrom)} ~ {formatDotDate(data.periodTo)}
            {data.batchId && `, 송금 묶음 ${data.batchId}`}
          </p>
          {data.status !== "PAID" && <Warnings warnings={data.warnings} />}
          {data.holdReason && <p className="mt-2 text-[13px] text-danger">보류 사유: {data.holdReason}</p>}
          <dl className="my-3 grid grid-cols-2 gap-2 sm:grid-cols-5">
            {([
              ["판매", data.salesAmount], ["수수료", data.fee], ["크리에이터 몫", data.salesAmount - data.fee],
              ["원천징수", data.withholding], ["지급액", data.amount],
            ] as const).map(([name, value]) => (
              <div key={name} className="rounded-lg border border-line px-3 py-2">
                <dt className="text-[12px] text-ink-sub">{name}</dt>
                <dd className="text-[15px] font-bold tabular-nums">{formatWon(value)}</dd>
              </div>
            ))}
          </dl>
          {!matches && <Notice tone="danger" className="mb-3">판매 내역의 합이 정산 금액과 달라요. 지급하지 말고 확인해 주세요.</Notice>}

          <div className="mb-1 flex items-center justify-between">
            <h3 className="text-[13px] font-bold">묶인 판매 {data.sales.length}건</h3>
            <Button size="sm" variant="outline" onClick={exportSales}>CSV 내려받기</Button>
          </div>
          <div className="max-h-60 overflow-auto">
            <table className="admin-table !min-w-0 [&_td]:!px-3 [&_th]:!px-3">
              <thead>
                <tr><th>판매일</th><th>컬렉션</th><th>구매자</th><th className="text-right">금액</th><th className="text-right">수수료</th></tr>
              </thead>
              <tbody>
                {data.sales.map((s) => (
                  <tr key={s.id}>
                    <td className="whitespace-nowrap tabular-nums">{formatDotDate(s.soldAt)}</td>
                    <td>{s.collectionTitle}{s.refunded && <span className="ml-1 text-[11px] text-danger">환불</span>}</td>
                    <td className="text-ink-sub">{s.buyerUsername}</td>
                    <td className="text-right tabular-nums">{formatWon(s.amount)}</td>
                    <td className="text-right tabular-nums">{formatWon(s.fee)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <h3 className="mt-4 mb-1 text-[13px] font-bold">처리 기록</h3>
          <ul className="space-y-1 text-[12px]">
            {data.events.map((e, i) => (
              <li key={i} className="flex flex-wrap gap-x-2">
                <span className="text-ink-faint tabular-nums">{time(e.at)}</span>
                <b>{ACTIONS[e.action]}</b>
                <span className="text-ink-sub">{e.actor === "system" ? "자동" : e.actor}</span>
                {e.note && <span className="text-ink-faint">{e.note}</span>}
              </li>
            ))}
          </ul>
        </>
      )}
    </BottomSheet>
  );
}
