import type { PurchaseRow } from "../fixtures/types.ts";

/** 환불을 승인할 수 없는 이유. 열람한 구매는 예외 없이 환불하지 않음 (#445) */
export type RefundBlock = "VIEWED" | "EXPIRED" | "SETTLED";

export function refundBlock({ viewedAt, requestedAt, deadline, settlementId }: {
  viewedAt: string | null; requestedAt: string; deadline: string; settlementId: string | null;
}): RefundBlock | null {
  if (settlementId) return "SETTLED";
  if (viewedAt) return "VIEWED";
  // 처리일이 아니라 신청일 기준
  return Date.parse(requestedAt) >= Date.parse(deadline) ? "EXPIRED" : null;
}

export function processingStatusOf(purchase: PurchaseRow) {
  if (purchase.refund?.processingStatus) return purchase.refund.processingStatus;
  if (purchase.status === "REFUND_REQUESTED") return "REQUESTED";
  if (purchase.status === "REFUND_REJECTED") return "REJECTED";
  if (purchase.status === "REFUNDED" && purchase.refund) return "COMPLETED";
  return null;
}

export function blocksPurchaseAccess(purchase: PurchaseRow) {
  const status = processingStatusOf(purchase);
  return status === "REQUESTED" || status === "PROCESSING" || status === "CANCEL_UNKNOWN";
}
