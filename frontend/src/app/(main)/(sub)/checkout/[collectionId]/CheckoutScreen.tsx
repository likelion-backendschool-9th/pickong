"use client";

import { useRef, useState } from "react";
import { useCollection } from "@/entities/collection";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatWon } from "@/shared/lib/money";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { EmptyState, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { usePreparePayment } from "../_api/paymentApi";
import { rememberPendingOrder } from "../_lib/paymentFlow";
import { requestCardCheckout } from "./_lib/tossCheckout";

function checkoutNotice(error: unknown): string {
  if (error instanceof ApiError) return errorMessage(error);
  const code = typeof error === "object" && error != null && "code" in error ? String(error.code) : "";
  if (code === "USER_CANCEL" || code === "PAY_PROCESS_CANCELED") return "결제를 취소했어요.";
  return "결제창을 열지 못했어요.";
}

export function CheckoutScreen({ collectionId }: { collectionId: string }) {
  const collection = useCollection(collectionId);
  const prepare = usePreparePayment();
  const [notice, setNotice] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);
  const startingRequest = useRef(false);
  const detail = collection.data;

  async function start() {
    if (startingRequest.current || prepare.isPending) return;
    startingRequest.current = true;
    setStarting(true);
    setNotice(null);
    try {
      const payment = await prepare.mutateAsync({ purpose: "COLLECTION", targetId: collectionId });
      if (!payment.orderId || !Number.isInteger(payment.amount) || payment.amount <= 0) {
        startingRequest.current = false;
        setStarting(false);
        setNotice("결제 정보를 확인하지 못했어요.");
        return;
      }
      rememberPendingOrder({ orderId: payment.orderId, collectionId, amount: payment.amount });
      const origin = window.location.origin;
      await requestCardCheckout({
        amount: payment.amount,
        orderId: payment.orderId,
        orderName: payment.orderName?.trim() || detail?.title || "컬렉션",
        successUrl: `${origin}${routes.checkoutSuccess()}`,
        failUrl: `${origin}${routes.checkoutFail()}`,
      });
    } catch (error) {
      startingRequest.current = false;
      setStarting(false);
      setNotice(checkoutNotice(error));
    }
  }

  return (
    <Screen>
      <TopBar title="결제" backHref={routes.collection(collectionId)} />
      {collection.isPending ? <Skeleton className="mx-4 mt-6 h-40" /> : null}
      {collection.isError ? <ErrorState message={errorMessage(collection.error)} /> : null}
      {detail && detail.isPurchased && detail.purchaseId ? (
        <EmptyState title="이미 구매한 컬렉션이에요" description="구매 당시 내용을 볼 수 있어요.">
          <ButtonLink href={routes.purchaseSnapshot(detail.purchaseId)} block>구매 콘텐츠 보기</ButtonLink>
        </EmptyState>
      ) : null}
      {detail && !(detail.isPurchased && detail.purchaseId) && !detail.canPurchase ? (
        <EmptyState title="지금은 구매할 수 없어요" description="판매 상태나 구매 조건을 다시 확인해 주세요.">
          <ButtonLink href={routes.collection(collectionId)}>컬렉션으로 돌아가기</ButtonLink>
        </EmptyState>
      ) : null}
      {detail && detail.canPurchase ? (
        <div className="px-4 py-6">
          <h1 className="text-[18px] font-bold">{detail.title}</h1>
          <p className="mt-2 text-[15px]">{detail.price != null ? formatWon(detail.price) : ""}</p>
          <p className="mt-3 text-[13px] text-ink-sub">결제 금액과 주문번호는 서버가 확인한 값만 사용해요.</p>
          {notice ? <Notice tone="danger" className="mt-4">{notice}</Notice> : null}
          {!collection.isSignedIn ? (
            <ButtonLink href={routes.login()} block className="mt-6">로그인하고 구매하기</ButtonLink>
          ) : (
            <Button block className="mt-6" onClick={start} loading={starting || prepare.isPending} disabled={starting || prepare.isPending}>
              구매하기
            </Button>
          )}
        </div>
      ) : null}
    </Screen>
  );
}
