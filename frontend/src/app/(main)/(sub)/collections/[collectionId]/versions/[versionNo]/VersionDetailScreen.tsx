"use client";

import { CATEGORY_LABEL, categoryLabel, type PlaceCategory } from "@/entities/place";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatDotDate } from "@/shared/lib/date";
import { ErrorState, Notice, Skeleton, Thumb } from "@/shared/ui/display";
import { Screen, TopBar } from "@/shared/ui/layout";
import { isNotVersionOwner, isVersionMissing, useCollectionVersion } from "../_api/versionApi";
import { formatVersionHours } from "../_lib/businessHours";

/** 판매 버전 상세 (소유자 전용, #291). 구매 당시 내용이라 지금 컬렉션 · 장소가 바뀌어도 그대로입니다. */
export function VersionDetailScreen({ collectionId, versionNo }: { collectionId: string; versionNo: string }) {
  const version = useCollectionVersion(collectionId, versionNo);
  const back = routes.collectionVersions(collectionId);

  if (version.isPending) return <Skeleton className="h-dvh rounded-none" />;

  if (version.isError) {
    return (
      <Screen>
        <TopBar title="판매 버전" backHref={back} />
        <ErrorState
          message={errorMessage(version.error)}
          onRetry={isVersionMissing(version.error) || isNotVersionOwner(version.error) ? undefined : () => version.refetch()}
        />
      </Screen>
    );
  }

  const v = version.data;
  return (
    <Screen>
      <TopBar title={`버전 ${v.versionNo}`} backHref={back} />
      <article className="px-5 pt-2 pb-10">
        <p className="text-[12px] text-ink-faint">{formatDotDate(v.createdAt)} · 장소 {v.placeCount}곳</p>
        <h2 className="mt-1 text-[20px] font-bold">{v.title}</h2>
        {v.description && <p className="mt-3 text-[14px] leading-relaxed text-ink-sub">{v.description}</p>}
        <Notice className="mt-4">구매 당시 내용이에요. 지금 컬렉션이나 장소가 바뀌어도 이 버전은 그대로예요.</Notice>
        <ol className="mt-6 space-y-3">
          {v.places.map((place) => (
            <li key={place.position} className="rounded-card border border-line px-4 py-3">
              <div className="flex gap-3">
                <div className="min-w-0 flex-1">
                  <div className="flex items-baseline gap-2">
                    <span className="text-[12px] text-ink-faint">{place.position + 1}</span>
                    <p className="text-[15px] font-bold">{place.name}</p>
                    <span className="text-[12px] text-ink-faint">{placeCategory(place.category)}</span>
                  </div>
                  {place.address && <p className="mt-1 text-[13px] text-ink-sub">{place.address}</p>}
                  {place.phone && <p className="mt-1 text-[13px] text-ink-sub">{place.phone}</p>}
                </div>
                {place.imageUrl && <Thumb src={place.imageUrl} alt={place.name} className="size-16" />}
              </div>
              {place.description && <p className="mt-2 text-[13px] leading-relaxed">{place.description}</p>}
              {place.businessHours.length > 0 && (
                <ul className="mt-2 space-y-0.5 text-[12px] text-ink-sub" aria-label="영업시간">
                  {place.businessHours.map((hours) => (
                    <li key={hours.dayOfWeek}>{formatVersionHours(hours)}</li>
                  ))}
                </ul>
              )}
            </li>
          ))}
        </ol>
      </article>
    </Screen>
  );
}

function placeCategory(category: string) {
  return Object.hasOwn(CATEGORY_LABEL, category) ? categoryLabel(category as PlaceCategory) : category;
}
