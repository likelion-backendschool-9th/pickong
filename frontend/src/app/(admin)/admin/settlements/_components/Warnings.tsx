import { formatDotDate } from "@/shared/lib/date";
import { Badge } from "@/shared/ui/display";
import type { Settlement } from "../../_api/adminApi";

export const hasWarning = ({ warnings }: Pick<Settlement, "warnings">) =>
  warnings.suspended || !!warnings.accountChangedAt || warnings.pendingRefunds > 0;

/** 송금 전에 확인해야 하는 것 */
export function Warnings({ warnings }: Pick<Settlement, "warnings">) {
  if (!hasWarning({ warnings })) return null;
  return (
    <span className="mt-1 flex flex-wrap gap-1 whitespace-nowrap">
      {warnings.suspended && <Badge tone="danger">이용 정지 회원</Badge>}
      {warnings.accountChangedAt && <Badge tone="warning">계좌 변경 {formatDotDate(warnings.accountChangedAt)}</Badge>}
      {warnings.pendingRefunds > 0 && <Badge tone="warning">환불 대기 {warnings.pendingRefunds}건</Badge>}
    </span>
  );
}
