import { useSyncExternalStore } from "react";
import type { PaymentResult } from "../_api/paymentApi";
import { purchasePathAfterPayment } from "../_api/paymentApi";

const PENDING_KEY = "pickong.payment.pending";

export interface PendingOrder {
  orderId: string;
  collectionId: string;
  amount: number;
}

export function rememberPendingOrder(order: PendingOrder): void {
  try {
    globalThis.sessionStorage?.setItem(PENDING_KEY, JSON.stringify(order));
  } catch {
    // 저장소를 사용할 수 없어도 서버가 결제 결과 URL을 검증합니다.
  }
}

const CONFIRM_ONCE = "pickong.payment.confirmOnce";
const claimedConfirms = new Set<string>();

/** 성공 주소를 새로고침하거나 개발 모드가 다시 그려도 같은 승인 요청을 자동으로 두 번 보내지 않습니다. */
export function claimConfirm(orderId: string, paymentKey: string): boolean {
  const token = `${orderId}:${paymentKey}`;
  if (claimedConfirms.has(token)) return false;
  try {
    const storage = globalThis.sessionStorage;
    if (storage?.getItem(CONFIRM_ONCE) === token) return false;
    storage?.setItem(CONFIRM_ONCE, token);
  } catch {
    // 저장소가 막혀 있으면 현재 페이지의 메모리로 중복을 막습니다.
  }
  claimedConfirms.add(token);
  return true;
}

function readPendingOrderText(): string | null {
  try {
    return globalThis.sessionStorage?.getItem(PENDING_KEY) ?? null;
  } catch {
    return null;
  }
}

function parsePendingOrder(raw: string | null): PendingOrder | null {
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as PendingOrder;
    if (!parsed.orderId || !parsed.collectionId || !Number.isInteger(parsed.amount)) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function readPendingOrder(): PendingOrder | null {
  return parsePendingOrder(readPendingOrderText());
}

export function clearPendingOrder(orderId: string): void {
  if (readPendingOrder()?.orderId !== orderId) return;
  try {
    globalThis.sessionStorage?.removeItem(PENDING_KEY);
  } catch {
    // 저장소 정리와 관계없이 결제 결과를 표시합니다.
  }
}

function subscribeToStorage(onChange: () => void): () => void {
  window.addEventListener("storage", onChange);
  return () => window.removeEventListener("storage", onChange);
}

export function usePendingOrder(): PendingOrder | null {
  return parsePendingOrder(useSyncExternalStore(subscribeToStorage, readPendingOrderText, () => null));
}

export function parseSuccessQuery(params: URLSearchParams): { paymentKey: string; orderId: string; amount: number } | null {
  const paymentKey = params.get("paymentKey")?.trim() ?? "";
  const orderId = params.get("orderId")?.trim() ?? "";
  const amount = Number(params.get("amount"));
  if (!paymentKey || !orderId || !Number.isInteger(amount) || amount <= 0) return null;
  return { paymentKey, orderId, amount };
}

/** 성공 URL에 도착한 것만으로는 구매 완료가 아닙니다. */
export function outcomeAfterConfirm(payment: PaymentResult): "purchase" | "pending" | "failed" | "incomplete" {
  if (purchasePathAfterPayment(payment)) return "purchase";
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
