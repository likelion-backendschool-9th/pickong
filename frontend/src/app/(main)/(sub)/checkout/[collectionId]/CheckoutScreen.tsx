"use client";

import { Lock } from "lucide-react";
import { useRef, useState } from "react";
import { useCollection } from "@/entities/collection";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatWon } from "@/shared/lib/money";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { CheckMark } from "@/shared/ui/controls";
import { EmptyState, ErrorState, Notice, Skeleton, Thumb } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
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
  const [agreed, setAgreed] = useState(false);
  const startingRequest = useRef(false);
  const detail = collection.data;

  async function start() {
    if (!agreed || startingRequest.current || prepare.isPending) return;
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
          <ButtonLink href={routes.purchase(detail.purchaseId)} block>구매 상세 보기</ButtonLink>
        </EmptyState>
      ) : null}
      {detail && !(detail.isPurchased && detail.purchaseId) && !detail.canPurchase ? (
        <EmptyState title="지금은 구매할 수 없어요" description="판매 상태나 구매 조건을 다시 확인해 주세요.">
          <ButtonLink href={routes.collection(collectionId)}>컬렉션으로 돌아가기</ButtonLink>
        </EmptyState>
      ) : null}
      {detail && detail.canPurchase ? (
        <>
          <div className="px-5 pt-2 pb-6">
            <section className="flex gap-3 rounded-card bg-fill p-3">
              <Thumb src={detail.coverImageUrl} alt="" className="size-16" />
              <div className="min-w-0 flex-1">
                <p className="truncate text-[15px] font-bold">{detail.title}</p>
                <p className="mt-0.5 text-[12px] text-ink-sub">
                  {detail.owner?.username} · 장소 {detail.placeCount}곳
                </p>
                <p className="mt-1 text-[12px] text-ink-faint">한 번 구매하면 계속 볼 수 있어요</p>
              </div>
            </section>

            <section className="mt-6 rounded-card border border-line px-4 py-3">
              <div className="flex items-baseline justify-between">
                <span className="text-[14px] font-bold">최종 결제 금액</span>
                <span className="text-[22px] font-bold tabular-nums">
                  {detail.price != null ? formatWon(detail.price) : ""}
                </span>
              </div>
              <p className="mt-2 text-[13px] text-ink-sub">결제 금액과 주문번호는 서버가 확인한 값만 사용해요.</p>
            </section>

            <button type="button" role="checkbox" aria-checked={agreed} onClick={() => setAgreed((value) => !value)}
              className="mt-5 flex w-full items-start gap-2.5 text-left">
              <CheckMark checked={agreed} />
              <span className="text-[12px] leading-relaxed text-ink-sub">
                주문 내용을 확인했어요. 구매 후 7일 안에는 환불을 신청할 수 있고, 디지털 콘텐츠라 장소 목록을 한 번이라도 열면 환불할 수 없어요.
              </span>
            </button>

            <p className="mt-4 flex items-center gap-1.5 text-[12px] text-ink-faint">
              <Lock size={13} aria-hidden /> 카드와 할부는 토스 결제창에서 선택해요.
            </p>
            {notice ? <Notice tone="danger" className="mt-4">{notice}</Notice> : null}
          </div>

          <BottomCta>
            <p className="mb-2 text-center text-[12px] text-ink-sub">콘텐츠를 열람하면 환불이 어렵습니다.</p>
            {!collection.isSignedIn ? (
              <ButtonLink href={routes.login()} block>로그인하고 구매하기</ButtonLink>
            ) : (
              <Button block onClick={start} loading={starting || prepare.isPending}
                disabled={!agreed || starting || prepare.isPending}>
                구매하기
              </Button>
            )}
          </BottomCta>
        </>
      ) : null}
    </Screen>
  );
}
