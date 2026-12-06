import { useMutation, useQueryClient } from "@tanstack/react-query";
import { http } from "@/shared/api/http";
import { routes } from "@/shared/config/routes";

/** 백엔드 PaymentResponse. 결제 준비와 승인이 같은 모양입니다. */
export interface PaymentResult {
  orderId: string;
  amount: number;
  status: "READY" | "APPROVING" | "APPROVED" | "FAILED";
  purpose: string;
  targetId: string | null;
  orderName: string | null;
  paymentKey: string | null;
  approvedAt: string | null;
  purchaseId: number | null;
}

export interface PreparePaymentInput {
  purpose: "COLLECTION";
  targetId: string;
}

export interface ConfirmPaymentInput {
  orderId: string;
  paymentKey: string;
  amount: number;
}

export const preparePayment = (input: PreparePaymentInput) => http.post<PaymentResult>("/payments/prepare", input);

export const confirmPayment = (input: ConfirmPaymentInput) => http.post<PaymentResult>("/payments/confirm", input);

export const listMyPayments = () => http.get<PaymentResult[]>("/me/payments");

/**
 * 컬렉션 결제가 승인되고 구매 ID가 있을 때만 구매 상세 경로를 만듭니다.
 * 구매 ID가 없거나 다른 목적이거나 승인이 아니면 이동하지 않습니다.
 */
export function purchasePathAfterPayment(payment: {
  status?: string | null;
  purpose?: string | null;
  purchaseId?: number | string | null;
}): string | null {
  if (payment.status !== "APPROVED" || payment.purpose !== "COLLECTION") return null;
  const purchaseId = String(payment.purchaseId ?? "");
  if (!/^[1-9]\d*$/.test(purchaseId)) return null;
  return routes.purchase(purchaseId);
}

export function usePreparePayment() {
  return useMutation({ mutationFn: preparePayment });
}

export function useConfirmPayment() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: confirmPayment,
    onSuccess: (payment) => {
      if (purchasePathAfterPayment(payment) == null) return;
      queryClient.invalidateQueries({ queryKey: ["me", "purchases"] });
      if (payment.targetId) queryClient.invalidateQueries({ queryKey: ["collections", payment.targetId] });
    },
  });
}
