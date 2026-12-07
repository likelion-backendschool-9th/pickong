"use client";

import { useRouter } from "next/navigation";
import { useRef } from "react";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { Button, ButtonLink } from "@/shared/ui/Button";
import { Badge, ErrorState, Notice, Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { isPurchaseMissing, useOpenPurchaseSnapshot, usePurchase } from "../_api/purchaseApi";
import { PURCHASE_STATUS, refundInProgress, refundProgressLabel } from "../_lib/refund";

export function PurchaseDetailScreen({ purchaseId }: { purchaseId: string }) {
  const { data, isPending, isError, error, refetch } = usePurchase(purchaseId);

  const router = useRouter();
  const open = useOpenPurchaseSnapshot(purchaseId);
  const opening = useRef(false);

  async function openContent() {
    if (opening.current) return;
    opening.current = true;
    try {
      const snapshot = await open.mutateAsync();
      if (snapshot) router.push(routes.purchaseSnapshot(snapshot.purchaseId));
    } catch {
      // The mutation exposes the error for the inline notice.
    } finally {
      opening.current = false;
    }
  }

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) {
    return (
      <Screen>
        <TopBar title="구매 상세" backHref={routes.purchases()} />
        <ErrorState
          message={isPurchaseMissing(error) ? "구매 내역을 찾을 수 없어요." : errorMessage(error)}
          onRetry={isPurchaseMissing(error) ? undefined : () => refetch()}
        />
      </Screen>
    );
  }

  const refundInfo = data.refundInfo;
  const status = PURCHASE_STATUS[refundInfo?.status ?? data.status];
  const blocked = refundInProgress(refundInfo);
  const active = data.status === "ACTIVE" && refundInfo?.status !== "REFUNDED";

  return (
    <Screen>
      <TopBar title="구매 상세" backHref={routes.purchases()} />
      <div className="px-5 pt-2 pb-8">
        <div className="flex items-center justify-between">
          <p className="text-[12px] text-ink-sub">구매 번호 {data.id}</p>
          <Badge tone={status.tone}>{blocked ? refundProgressLabel(refundInfo) : status.label}</Badge>
        </div>
        <h2 className="mt-3 text-[20px] font-bold">{data.title ?? "제목을 확인할 수 없어요"}</h2>
        <dl className="mt-6 space-y-3 text-[14px]">
          <Row label="결제 금액" value={formatWon(data.amount)} />
          <Row label="구매일" value={formatDotDate(data.purchasedAt)} />
          <Row label="최초 열람" value={data.firstViewedAt ? formatDotDate(data.firstViewedAt) : "아직 열람하지 않았어요"} />
        </dl>
        {active && !blocked && !data.firstViewedAt && (
          <div className="mt-8 space-y-3">
            <p className="text-[13px] text-ink-sub">열람하면 환불이 어려워요. 열람 전 7일 안에는 환불을 신청할 수 있어요</p>
            {open.isError && <Notice tone="danger">{errorMessage(open.error)}</Notice>}
            <Button block onClick={openContent} loading={open.isPending}>구매 콘텐츠 열기</Button>
          </div>
        )}
        {active && !blocked && data.firstViewedAt && (
          <ButtonLink href={routes.purchaseSnapshot(data.id)} block className="mt-8">
            구매 콘텐츠 보기
          </ButtonLink>
        )}
        {blocked && <Notice tone="info" className="mt-8">환불을 확인하는 동안 구매 콘텐츠를 열 수 없어요.</Notice>}
        {refundInfo?.refund?.rejectReason && (
          <Notice tone="danger" className="mt-4">거절 사유: {refundInfo.refund.rejectReason}</Notice>
        )}
        {refundInfo?.refundable && (
          <ButtonLink href={routes.refund(data.id)} variant="outline" block className="mt-3">환불 신청</ButtonLink>
        )}
        {!active && (
          <p className="mt-8 rounded-card bg-fill px-4 py-3 text-[13px] leading-relaxed text-ink-sub">
            환불된 구매는 콘텐츠를 볼 수 없어요. 구매 기록만 확인할 수 있어요.
          </p>
        )}
      </div>
    </Screen>
  );
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <div className="flex items-baseline justify-between gap-4 border-b border-line pb-3">
      <dt className="text-ink-sub">{label}</dt>
      <dd className="text-right font-medium">{value}</dd>
    </div>
  );
}
