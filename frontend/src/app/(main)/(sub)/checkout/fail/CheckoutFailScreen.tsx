"use client";

import { useQuery } from "@tanstack/react-query";
import { useSearchParams } from "next/navigation";
import { routes } from "@/shared/config/routes";
import { ButtonLink } from "@/shared/ui/Button";
import { EmptyState } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { listMyPayments, purchasePathAfterPayment } from "../_api/paymentApi";
import { failCopy, usePendingOrder } from "../_lib/paymentFlow";

export function CheckoutFailScreen() {
  const params = useSearchParams();
  const code = params.get("code");
  const orderId = params.get("orderId");
  const copy = failCopy(code);
  const pending = usePendingOrder();
  const payments = useQuery({
    queryKey: ["me", "payments"],
    queryFn: listMyPayments,
    enabled: Boolean(orderId),
  });
  const matched = payments.data?.find((payment) => payment.orderId === orderId) ?? null;
  const purchasePath = matched ? purchasePathAfterPayment(matched) : null;
  const back = pending ? routes.collection(pending.collectionId) : routes.collections();
  const statusText = matched?.status === "APPROVING"
    ? "서버에서는 아직 결제 확인 중이에요."
    : matched?.status === "FAILED"
      ? "서버에서는 이 주문이 완료되지 않았어요."
      : matched?.status === "APPROVED" && !purchasePath
        ? "승인은 확인됐지만 구매 번호를 찾지 못했어요."
        : null;

  return (
    <Screen>
      <TopBar title="결제" backHref={back} />
      <EmptyState title={copy.title} description={copy.description}>
        {statusText ? <p className="text-[13px] text-ink-sub">{statusText}</p> : null}
        {purchasePath ? <ButtonLink href={purchasePath} block>구매 상세 보기</ButtonLink> : null}
        <ButtonLink href={back} variant={purchasePath ? "outline" : "primary"} block>구매 화면으로 돌아가기</ButtonLink>
      </EmptyState>
    </Screen>
  );
}
