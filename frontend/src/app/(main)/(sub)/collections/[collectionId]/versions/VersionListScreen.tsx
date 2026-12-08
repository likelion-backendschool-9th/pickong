"use client";

import Link from "next/link";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { Badge, EmptyState, ErrorState, Skeleton } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { isNotVersionOwner, isVersionMissing, useCollectionVersions } from "./_api/versionApi";

/** 판매 버전 목록 (소유자 전용, #290). 최신 버전부터 보여 줍니다. */
export function VersionListScreen({ collectionId }: { collectionId: string }) {
  const versions = useCollectionVersions(collectionId);

  return (
    <Screen>
      <TopBar title="판매 버전" backHref={routes.collection(collectionId)} />
      {versions.isPending ? (
        <div className="space-y-3 px-5 pt-2">
          <Skeleton className="h-24" />
          <Skeleton className="h-24" />
        </div>
      ) : versions.isError ? (
        <ErrorState
          message={errorMessage(versions.error)}
          onRetry={isVersionMissing(versions.error) || isNotVersionOwner(versions.error) ? undefined : () => versions.refetch()}
        />
      ) : versions.data.length === 0 ? (
        <EmptyState
          className="pt-24"
          title="아직 팔린 버전이 없어요"
          description="누군가 구매하면 그때의 컬렉션 내용이 버전으로 남아요."
        />
      ) : (
        <div className="px-5 pt-2 pb-10">
          <p className="text-[13px] leading-relaxed text-ink-sub">
            구매할 때 내용이 바뀌었으면 새 버전이 생겨요. 구매자는 자기가 산 버전을 계속 봐요.
          </p>
          <ol className="mt-4 space-y-3">
            {versions.data.map((v) => (
              <li key={v.versionNo}>
                <Link
                  href={routes.collectionVersion(collectionId, v.versionNo)}
                  className="block rounded-card border border-line px-4 py-3"
                >
                  <div className="flex items-center gap-2">
                    <Badge tone="neutral">버전 {v.versionNo}</Badge>
                    <span className="text-[12px] text-ink-faint">{formatDotDate(v.createdAt)}</span>
                  </div>
                  <p className="mt-2 text-[15px] font-bold">{v.title}</p>
                  {v.description && <p className="mt-1 line-clamp-2 text-[13px] text-ink-sub">{v.description}</p>}
                  <p className="mt-1 text-[12px] text-ink-faint">장소 {v.placeCount}곳</p>
                </Link>
              </li>
            ))}
          </ol>
        </div>
      )}
    </Screen>
  );
}
