"use client";

import { useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useRef } from "react";
import { ApiError } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { EmptyState, Notice } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { snapshotPathAfterPayment, useConfirmPayment } from "../_api/paymentApi";
import {
  claimConfirm, clearPendingOrder, confirmFailureKind, outcomeAfterConfirm,
  parseSuccessQuery, readPendingOrder, usePendingOrder,
} from "../_lib/paymentFlow";

export function CheckoutSuccessScreen() {
  const params = useSearchParams();
  const router = useRouter();
  const query = parseSuccessQuery(params);
  const { orderId, paymentKey, amount } = query ?? {};
  const pending = usePendingOrder();
  const { mutateAsync, data, error, isPending: running } = useConfirmPayment();
  const confirming = useRef(false);

  const confirmAgain = useCallback(async () => {
    if (!orderId || !paymentKey || amount === undefined || confirming.current) return;
    const saved = readPendingOrder();
    if (saved?.orderId === orderId && saved.amount !== amount) return;
    confirming.current = true;
    try {
      const payment = await mutateAsync({ orderId, paymentKey, amount }).catch(() => null);
      const path = payment && snapshotPathAfterPayment(payment);
      if (path) {
        clearPendingOrder(orderId);
        router.replace(path);
      }
    } finally {
      confirming.current = false;
    }
  }, [orderId, paymentKey, amount, mutateAsync, router]);

  useEffect(() => {
    if (orderId && paymentKey && claimConfirm(orderId, paymentKey)) void confirmAgain();
  }, [orderId, paymentKey, confirmAgain]);

  const mismatch = pending && pending.orderId === orderId && pending.amount !== amount;
  const outcome = data && outcomeAfterConfirm(data);
  const failure = error && confirmFailureKind(error instanceof ApiError ? error.code : undefined);
  const phase = mismatch ? "mismatch" : failure
    ?? (outcome === "incomplete" ? "error" : outcome === "snapshot" ? "idle" : outcome ?? "idle");
  const message = failure === "error" ? "결제 결과를 확인하지 못했어요. 새 결제는 만들지 않았어요." : null;
  const back = pending ? routes.collection(pending.collectionId) : routes.purchases();

  return (
    <Screen>
      <TopBar title="결제 확인" backHref={back} />
      {!query ? (
        <EmptyState title="결제 정보가 없어요" description="결제 성공 주소에 필요한 값이 없습니다. 구매 완료로 처리하지 않아요.">
          <ButtonLink href={back}>돌아가기</ButtonLink>
        </EmptyState>
      ) : phase === "idle" ? (
        <EmptyState title="결제를 확인하고 있어요" description="토스 화면으로 돌아왔어도, 서버 승인이 끝나기 전에는 구매가 완료되지 않아요.">
          <Button block onClick={confirmAgain} loading={running} disabled={running}>승인 확인</Button>
        </EmptyState>
      ) : null}
      {phase === "pending" ? (
        <EmptyState title="결제 확인 중이에요" description="결과가 아직 확정되지 않았어요. 같은 주문만 다시 확인할 수 있고, 새 결제는 만들지 않아요.">
          <Button block onClick={confirmAgain} loading={running} disabled={running}>다시 확인</Button>
          <ButtonLink href={routes.purchases()} variant="outline" block>구매 내역 보기</ButtonLink>
        </EmptyState>
      ) : null}
      {phase === "failed" ? (
        <EmptyState title="결제가 완료되지 않았어요" description="구매 권한은 만들어지지 않았어요.">
          <ButtonLink href={back}>컬렉션으로 돌아가기</ButtonLink>
        </EmptyState>
      ) : null}
      {phase === "mismatch" ? (
        <EmptyState title="결제 금액이 달라요" description="서버가 발급한 금액과 달라 구매를 완료하지 않았어요.">
          <ButtonLink href={back}>돌아가기</ButtonLink>
        </EmptyState>
      ) : null}
      {phase === "error" ? (
        <EmptyState title="결제 결과를 확인하지 못했어요" description={message ?? "잠시 후 같은 주문으로 다시 확인해 주세요."}>
          {message ? <Notice tone="danger">{message}</Notice> : null}
          <Button block onClick={confirmAgain} loading={running} disabled={running}>다시 확인</Button>
        </EmptyState>
      ) : null}
    </Screen>
  );
}
