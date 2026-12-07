import { formatWon } from "@/shared/lib/money";
import type { Accrual } from "../../_api/adminApi";
import { CreatorButton, type CreatorRef } from "./CreatorButton";

/** 마감 전 크리에이터별 누적 금액 */
export function WaitingTable({ rows, onOpen }: { rows: Accrual[]; onOpen: (creator: CreatorRef) => void }) {
  return (
    <div className="admin-scroll">
      <table className="admin-table">
        <thead>
          <tr>
            <th>크리에이터</th>
            <th className="text-right">판매</th>
            <th className="text-right">세전 누적액</th>
            <th>최소 금액까지</th>
            <th className="text-right">환불 가능 기간 · 처리 대기</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((a, i) => {
            const percent = Math.min(100, Math.floor((a.share / a.minAmount) * 100));
            return (
              <tr key={a.creator?.id ?? i}>
                <td><CreatorButton creator={a.creator} onOpen={onOpen} /></td>
                <td className="text-right tabular-nums">
                  {formatWon(a.salesAmount)}
                  <span className="block text-ink-faint">{a.salesCount}건</span>
                </td>
                <td className="text-right font-bold tabular-nums">{formatWon(a.share)}</td>
                <td className="min-w-44">
                  <span className="block h-1.5 overflow-hidden rounded-full bg-fill">
                    <span className="block h-full bg-admin-gauge" style={{ width: `${percent}%` }} />
                  </span>
                  <span className="text-[12px] text-ink-faint tabular-nums">{a.eligible ? "최소 금액 충족" : formatWon(a.minAmount - a.share) + " 부족"}</span>
                </td>
                <td className="text-right tabular-nums">{formatWon(a.pendingShare)}</td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
