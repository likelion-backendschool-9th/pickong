"use client";

import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { formatWon } from "@/shared/lib/money";
import { ButtonLink } from "@/shared/ui/Button";
import { Badge, ErrorState, Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { isPurchaseMissing, usePurchase } from "../_api/purchaseApi";
import { PURCHASE_STATUS } from "../_lib/refund";

export function PurchaseDetailScreen({ purchaseId }: { purchaseId: string }) {
  const { data, isPending, isError, error, refetch } = usePurchase(purchaseId);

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

  const status = PURCHASE_STATUS[data.status];
  const opened = data.status === "ACTIVE";

  return (
    <Screen>
      <TopBar title="구매 상세" backHref={routes.purchases()} />
      <div className="px-5 pt-2 pb-8">
        <div className="flex items-center justify-between">
          <p className="text-[12px] text-ink-sub">구매 번호 {data.id}</p>
          <Badge tone={status.tone}>{status.label}</Badge>
        </div>
        <h2 className="mt-3 text-[20px] font-bold">{data.title ?? "제목을 확인할 수 없어요"}</h2>
        <dl className="mt-6 space-y-3 text-[14px]">
          <Row label="결제 금액" value={formatWon(data.amount)} />
          <Row label="구매일" value={formatDotDate(data.purchasedAt)} />
          <Row label="최초 열람" value={data.firstViewedAt ? formatDotDate(data.firstViewedAt) : "아직 열람하지 않았어요"} />
        </dl>
        {opened ? (
          <ButtonLink href={routes.purchaseSnapshot(data.id)} block className="mt-8">
            구매 콘텐츠 보기
          </ButtonLink>
        ) : (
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
