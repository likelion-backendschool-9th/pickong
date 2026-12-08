"use client";

import { CATEGORY_LABEL, categoryLabel, type PlaceCategory } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { ButtonLink } from "@/shared/ui/Button";
import { ErrorState, Skeleton, Thumb } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { refundInProgress } from "../../_lib/refund";
import {
  isPurchaseMissing,
  isRefundBlocked,
  isSnapshotClosed,
  isSnapshotHidden,
  usePurchase,
  usePurchaseSnapshot,
} from "../../_api/purchaseApi";

export function PurchaseSnapshotScreen({ purchaseId }: { purchaseId: string }) {
  const purchase = usePurchase(purchaseId);
  const refundPending = refundInProgress(purchase.data?.refundInfo);
  const canOpen = purchase.data?.status === "ACTIVE" && !refundPending;
  const snapshot = usePurchaseSnapshot(purchaseId, canOpen);

  if (purchase.isPending || (canOpen && snapshot.isPending)) return <Skeleton className="h-dvh rounded-none" />;

  if (purchase.isError) {
    return (
      <Screen>
        <TopBar title="구매 콘텐츠" backHref={routes.purchase(purchaseId)} />
        <ErrorState
          message={isPurchaseMissing(purchase.error) ? "구매 내역을 찾을 수 없어요." : errorMessage(purchase.error)}
          onRetry={isPurchaseMissing(purchase.error) ? undefined : () => purchase.refetch()}
        />
      </Screen>
    );
  }

  if (refundPending || (snapshot.isError && isRefundBlocked(snapshot.error))) {
    return (
      <Screen>
        <TopBar title="구매 콘텐츠" backHref={routes.purchase(purchaseId)} />
        <ErrorState message="환불을 확인하는 동안 구매 콘텐츠를 열 수 없어요." />
      </Screen>
    );
  }

  if (!canOpen || (snapshot.isError && isSnapshotClosed(snapshot.error))) {
    return (
      <Screen>
        <TopBar title="구매 콘텐츠" backHref={routes.purchase(purchaseId)} />
        <ErrorState message="환불된 구매는 콘텐츠를 볼 수 없어요." />
      </Screen>
    );
  }

  if (snapshot.isError && isSnapshotHidden(snapshot.error)) {
    return (
      <Screen>
        <TopBar title="구매 콘텐츠" backHref={routes.purchase(purchaseId)} />
        <ErrorState message="운영 정책에 따라 지금은 볼 수 없는 컬렉션이에요." />
      </Screen>
    );
  }

  if (snapshot.isError) {
    return (
      <Screen>
        <TopBar title="구매 콘텐츠" backHref={routes.purchase(purchaseId)} />
        <ErrorState
          message={isPurchaseMissing(snapshot.error) ? "구매 내역을 찾을 수 없어요." : errorMessage(snapshot.error)}
          onRetry={isPurchaseMissing(snapshot.error) ? undefined : () => snapshot.refetch()}
        />
      </Screen>
    );
  }

  const data = snapshot.data;
  if (!data) return <Skeleton className="h-dvh rounded-none" />;

  return (
    <Screen>
      <TopBar title="구매 콘텐츠" backHref={routes.purchase(purchaseId)} />
      <article className="px-5 pt-2 pb-10">
        <h2 className="text-[20px] font-bold">{data.title ?? "제목을 확인할 수 없어요"}</h2>
        {data.description && <p className="mt-3 text-[14px] leading-relaxed text-ink-sub">{data.description}</p>}
        {!data.firstViewedAt && (
          <div className="mt-6 space-y-3">
            <p className="text-[14px] text-ink-sub">장소 {data.placeCount}개 · 구매 상세에서 콘텐츠를 열 수 있어요.</p>
            <ButtonLink href={routes.purchase(purchaseId)} block>구매 상세 보기</ButtonLink>
          </div>
        )}
        {data.firstViewedAt && (data.places.length === 0 ? (
          <p className="mt-8 text-[14px] text-ink-sub">저장된 장소가 없어요.</p>
        ) : (
          <ol className="mt-6 space-y-3">
            {data.places.map((place) => (
              <li key={place.position} className="flex gap-3 rounded-card border border-line px-4 py-3">
                <div className="min-w-0 flex-1">
                  <p className="text-[12px] text-ink-faint">{place.position + 1}</p>
                  <p className="mt-1 text-[15px] font-bold">{place.name}</p>
                  {place.address && <p className="mt-1 text-[13px] text-ink-sub">{place.address}</p>}
                  {place.category && <p className="mt-1 text-[12px] text-ink-faint">{placeCategory(place.category)}</p>}
                </div>
                {place.imageUrl && <Thumb src={place.imageUrl} alt={place.name} className="size-16" />}
              </li>
            ))}
          </ol>
        ))}
      </article>
    </Screen>
  );
}

function placeCategory(category: string) {
  return Object.hasOwn(CATEGORY_LABEL, category) ? categoryLabel(category as PlaceCategory) : category;
}
