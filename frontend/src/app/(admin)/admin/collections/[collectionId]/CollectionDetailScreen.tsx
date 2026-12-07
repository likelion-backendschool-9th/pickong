"use client";

import Link from "next/link";
import { ApiError, errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { BackendPending } from "../../_components/BackendPending";
import { ReportCard, ReportPage } from "../../_components/Report";
import { isBackendMissing } from "../../_lib/backendMissing";
import { reportReasonLabel } from "../../_lib/labels";
import { useAdminCollection } from "../_api/collectionsApi";
import { CollectionState, visibilityLabel, won } from "../_components/CollectionState";

export function CollectionDetailScreen({ collectionId }: { collectionId: string }) {
  const { data, isPending, isError, error, refetch } = useAdminCollection(collectionId);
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
            <div><dt className="text-ink-sub">처리 중인 환불</dt><dd className="mt-1 font-medium">{data.pendingRefundCount.toLocaleString()}건</dd></div>
            {data.netSales !== null && <div><dt className="text-ink-sub">순매출</dt><dd className="mt-1 font-medium">{won(data.netSales)}</dd></div>}
          </dl>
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
    </ReportPage>
  );
}
