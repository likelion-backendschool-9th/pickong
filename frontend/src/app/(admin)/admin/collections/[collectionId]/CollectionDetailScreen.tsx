"use client";

import Link from "next/link";
import { useState } from "react";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Button } from "@/shared/ui/Button";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { adminRatingText, adminSalesText } from "@/entities/collection";
import { BackendPending } from "../../_components/BackendPending";
import { ReasonSheet } from "../../_components/ReasonSheet";
import { ReportCard, ReportPage } from "../../_components/Report";
import { useAdminSession } from "../../_lib/adminSession";
import { isBackendMissing } from "../../_lib/backendMissing";
import { reportReasonLabel } from "../../_lib/labels";
import { can } from "../../_lib/permissions";
import { useAdminCollection, useAdminCollectionAction, type CollectionAction } from "../_api/collectionsApi";
import { CollectionState, visibilityLabel, won } from "../_components/CollectionState";

const actions: Record<CollectionAction, { label: string; description: string; danger: boolean }> = {
  HIDE: { label: "컬렉션 숨김", description: "다른 회원에게 컬렉션이 표시되지 않고 신규 판매가 중지됩니다. 기존 구매자는 구매 버전을 계속 볼 수 있습니다.", danger: true },
  RESTORE: { label: "숨김 해제", description: "원래 공개 범위로 돌아갑니다. 숨기기 전에 판매 중이었어도 판매는 자동으로 시작되지 않습니다.", danger: false },
  BLOCK_SALE: { label: "판매 중지", description: "판매를 중지하는 동안 소유자가 판매를 다시 시작할 수 없습니다. 기존 구매 내역은 유지됩니다.", danger: true },
  UNBLOCK_SALE: { label: "판매 중지 해제", description: "소유자가 다시 판매를 시작할 수 있게 됩니다. 판매는 자동으로 시작되지 않습니다.", danger: false },
};

export function CollectionDetailScreen({ collectionId }: { collectionId: string }) {
  const role = useAdminSession()?.role;
  const { data, isPending, isError, error, refetch } = useAdminCollection(collectionId);
  const change = useAdminCollectionAction(collectionId);
  const [action, setAction] = useState<CollectionAction | null>(null);
  const selected = action ? actions[action] : null;

  function ask(value: CollectionAction) {
    change.reset();
    setAction(value);
  }

  const back = (
    <Link href={routes.adminCollections()} className="text-sm font-bold text-primary-deep hover:underline">컬렉션 목록으로</Link>
  );
  if (isPending) return <ReportPage title="컬렉션 상세" aside={back}><Skeleton className="h-64" /></ReportPage>;
  if (isError) {
    return (
      <ReportPage title="컬렉션 상세" aside={back}>
        {error instanceof ApiError && error.code === "COLLECTION_NOT_FOUND" ? <EmptyState title="컬렉션을 찾을 수 없어요" />
          : isBackendMissing(error) ? <BackendPending />
            : <ErrorState message={errorMessage(error)} onRetry={() => refetch()} />}
      </ReportPage>
    );
  }

  const { collection } = data;
  return (
    <ReportPage title={collection.title} description={data.description ?? undefined} aside={back}>
      <ReportCard title="운영 상태">
        <div className="space-y-4 px-5 py-4">
          <CollectionState collection={collection} />
          <dl className="grid grid-cols-2 gap-4 text-sm md:grid-cols-3">
            <div><dt className="text-ink-sub">소유자</dt><dd className="mt-1 font-medium">{collection.owner ?? "탈퇴한 사용자"}</dd></div>
            <div><dt className="text-ink-sub">공개 범위</dt><dd className="mt-1 font-medium">{visibilityLabel[collection.visibility]}</dd></div>
            <div><dt className="text-ink-sub">가격</dt><dd className="mt-1 font-medium">{collection.price === null ? "무료" : won(collection.price)}</dd></div>
            <div><dt className="text-ink-sub">구매</dt><dd className="mt-1 font-medium">{collection.purchaseCount.toLocaleString()}건</dd></div>
            <div><dt className="text-ink-sub">판매</dt><dd className="mt-1 font-medium">{adminSalesText(collection.price, collection.salesCount)}</dd></div>
            <div><dt className="text-ink-sub">별점</dt><dd className="mt-1 font-medium">{adminRatingText(collection.price, collection.ratingAverage, collection.ratingCount)}</dd></div>
            <div><dt className="text-ink-sub">처리 중인 환불</dt><dd className="mt-1 font-medium">{data.pendingRefundCount.toLocaleString()}건</dd></div>
            {data.netSales !== null && <div><dt className="text-ink-sub">환불 제외 판매액</dt><dd className="mt-1 font-medium">{won(data.netSales)}</dd></div>}
          </dl>
          <div className="flex flex-wrap gap-2">
            <Button size="sm" variant="outline" onClick={() => ask(collection.hidden ? "RESTORE" : "HIDE")}>
              {collection.hidden ? "숨김 해제" : "컬렉션 숨김"}
            </Button>
            {can(role, "MANAGE_COLLECTION_SALES") && (collection.price !== null || collection.saleBlocked) && (
              <Button size="sm" variant="outline" onClick={() => ask(collection.saleBlocked ? "UNBLOCK_SALE" : "BLOCK_SALE")}>
                {collection.saleBlocked ? "판매 중지 해제" : "판매 중지"}
              </Button>
            )}
          </div>
        </div>
      </ReportCard>
      <div className="grid items-start gap-4 lg:grid-cols-2">
        <ReportCard title="포함된 장소" note={`${data.places.length}곳`}>
          {data.places.length === 0 ? <EmptyState title="포함된 장소가 없어요" /> : (
            <ol className="divide-y divide-line text-sm">
              {data.places.map((place, index) => (
                <li key={`${place.id}-${index}`} className="flex gap-3 px-5 py-3">
                  <span className="text-ink-faint tabular-nums">{index + 1}</span>{place.name}
                </li>
              ))}
            </ol>
          )}
        </ReportCard>
        <ReportCard title="최근 신고 내역" note="최대 20건">
          {data.reports.length === 0 ? <EmptyState title="접수된 신고가 없어요" /> : (
            <ul className="divide-y divide-line text-sm">
              {data.reports.map((report) => (
                <li key={report.id} className="flex flex-wrap items-center justify-between gap-2 px-5 py-3">
                  <span>{reportReasonLabel(report.reason)}</span>
                  <div className="flex items-center gap-2">
                    <time dateTime={report.createdAt} className="text-[12px] text-ink-sub">
                      {new Date(report.createdAt).toLocaleDateString("ko-KR", { timeZone: "Asia/Seoul" })}
                    </time>
                    <Badge tone={report.status === "PENDING" ? "warning" : "neutral"}>
                      {report.status === "PENDING" ? "대기" : "처리 완료"}
                    </Badge>
                  </div>
                </li>
              ))}
            </ul>
          )}
        </ReportCard>
      </div>
      {action && selected && (
        <ReasonSheet open title={selected.label} description={selected.description} placeholder="처리 사유를 입력해 주세요"
          confirmLabel={selected.label} danger={selected.danger} loading={change.isPending} error={change.error}
          onClose={() => setAction(null)} onConfirm={(reason) => {
            change.mutate({ action, reason }, { onSuccess: () => setAction(null) });
          }} />
      )}
    </ReportPage>
  );
}
