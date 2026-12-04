import type { PaymentResult } from "../_api/paymentApi";
import { snapshotPathAfterPayment } from "../_api/paymentApi";

const PENDING_KEY = "pickong.payment.pending";

export interface PendingOrder {
  orderId: string;
  collectionId: string;
  amount: number;
}

export function rememberPendingOrder(order: PendingOrder): void {
  sessionStorage.setItem(PENDING_KEY, JSON.stringify(order));
}

const CONFIRM_ONCE = "pickong.payment.confirmOnce";

/** 성공 주소를 새로고침하거나 개발 모드가 다시 그려도 같은 승인 요청을 자동으로 두 번 보내지 않습니다. */
export function claimConfirm(orderId: string, paymentKey: string): boolean {
  const token = `${orderId}:${paymentKey}`;
  if (sessionStorage.getItem(CONFIRM_ONCE) === token) return false;
  sessionStorage.setItem(CONFIRM_ONCE, token);
  return true;
}

export function readPendingOrder(): PendingOrder | null {
  const raw = sessionStorage.getItem(PENDING_KEY);
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as PendingOrder;
    if (!parsed.orderId || !parsed.collectionId || !Number.isInteger(parsed.amount)) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function parseSuccessQuery(params: URLSearchParams): { paymentKey: string; orderId: string; amount: number } | null {
  const paymentKey = params.get("paymentKey")?.trim() ?? "";
  const orderId = params.get("orderId")?.trim() ?? "";
  const amount = Number(params.get("amount"));
  if (!paymentKey || !orderId || !Number.isInteger(amount) || amount <= 0) return null;
  return { paymentKey, orderId, amount };
}

/** 성공 URL에 도착한 것만으로는 구매 완료가 아닙니다. */
export function outcomeAfterConfirm(payment: PaymentResult): "snapshot" | "pending" | "failed" | "incomplete" {
  if (snapshotPathAfterPayment(payment)) return "snapshot";
  if (payment.status === "APPROVING") return "pending";
  if (payment.status === "FAILED") return "failed";
  return "incomplete";
}

export function confirmFailureKind(code: string | undefined): "pending" | "failed" | "mismatch" | "error" {
  if (code === "PAYMENT_RESULT_UNKNOWN" || code === "PAYMENT_IN_PROGRESS" || code === "PAYMENT_COMPENSATION_UNKNOWN") {
    return "pending";
  }
  if (code === "PAYMENT_AMOUNT_MISMATCH" || code === "PAYMENT_PRICE_CHANGED") return "mismatch";
  if (code === "PAYMENT_FAILED") return "failed";
  return "error";
}

export function failCopy(code: string | null): { title: string; description: string } {
  if (code === "PAY_PROCESS_CANCELED" || code === "USER_CANCEL") {
    return { title: "결제를 취소했어요", description: "결제는 진행되지 않았어요. 컬렉션으로 돌아가 다시 시도할 수 있어요." };
  }
  return { title: "결제에 실패했어요", description: "잠시 후 다시 시도해 주세요. 같은 주문을 자동으로 다시 만들지는 않아요." };
}
