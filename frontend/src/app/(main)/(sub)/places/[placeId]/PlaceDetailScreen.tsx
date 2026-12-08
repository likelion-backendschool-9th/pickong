"use client";

import { ChevronRight, Hash, MapPin, Pencil, Quote } from "lucide-react";
import Link from "next/link";
import { useState } from "react";
import { useMyCollections } from "@/entities/collection";
import { categoryLabel, displayPhoto, usePlaceDetail } from "@/entities/place";
import { CollectionAddSheet, PlaceSaveToggle } from "@/features/save-place";
import { errorMessage } from "@/shared/api/errors";
import { routes } from "@/shared/config/routes";
import { formatShortDate } from "@/shared/lib/date";
import { MapView } from "@/shared/map";
import { ButtonLink } from "@/shared/ui/Button";
import { Chip } from "@/shared/ui/controls";
import { Badge, ErrorState, Photo, SectionTitle, Skeleton, Thumb } from "@/shared/ui/display";
import { BottomCta, Screen, TopBar } from "@/shared/ui/layout";
import { SubmitPlaceHint } from "../../../_components/SubmitPlaceHint";
import { usePlaceTags } from "./_api/myRecordApi";

function displayedTime(minutes: number) {
  if (minutes === 1440) return "24:00";
  const hour = String(Math.floor(minutes / 60) % 24).padStart(2, "0");
  const minute = String(minutes % 60).padStart(2, "0");
  return `${minutes > 1440 ? "다음 날 " : ""}${hour}:${minute}`;
}

export function PlaceDetailScreen({ id }: { id: string }) {
  const { data, isPending, isError, error } = usePlaceDetail(id);
  const { data: collections = [] } = useMyCollections(data?.hasPersonalRecords === true);
  const [collectionOpen, setCollectionOpen] = useState(false);

  if (isPending) return <Skeleton className="h-dvh rounded-none" />;
  if (isError) return <ErrorState message={errorMessage(error)} />;

  const { place, saved, discoveredFrom, visits } = data;
  // 내가 올린 사진이 있으면 장소 기본 사진 대신 보여 줍니다 (#301)
  const hero = displayPhoto({ photo: saved?.photo ?? null, place });
  const inCollections = saved?.collectionIds.map((cid) => collections.find((c) => c.id === cid)?.title).filter(Boolean) ?? [];

  return (
    <Screen>
      <TopBar
        title="장소 상세"
        backHref={routes.map()}
        right={
          data.isOwner && (
            <Link href={routes.editPlace(place.id)} aria-label="장소 수정" className="inline-flex size-11 items-center justify-center rounded-full active:bg-fill">
              <Pencil size={19} strokeWidth={1.8} />
            </Link>
          )
        }
      />
      {hero && (
        <div className="relative aspect-[16/10] w-full bg-fill">
          <Photo src={hero.url} alt={place.name} priority />
        </div>
      )}
      <div className="px-5 pt-4 pb-6">
        <div className="flex items-center gap-2">
          <h2 className="text-[22px] font-bold">{place.name}</h2>
          {place.isCustom && <Badge tone="neutral">직접 지정</Badge>}
        </div>
        <p className="mt-1 text-[13px] text-ink-sub">
          {place.address} · {categoryLabel(place.category)}
        </p>
        <div className="mt-3 flex flex-wrap gap-2">
          <PlaceSaveToggle place={place} savedId={saved?.id ?? null} />
          {/* 이미 찜콩한 장소도 나중에 컬렉션에 담을 수 있습니다 (#548) */}
          {saved && <Chip onClick={() => setCollectionOpen(true)} icon={<MapPin size={14} />}>
            컬렉션에 담기
          </Chip>}
          {saved?.visitStatus === "VISITED" && <Badge tone="neutral" className="h-8 px-2.5">방문 완료</Badge>}
        </div>
        {saved && (
          <p className="mt-2 text-[12px] text-ink-faint">
            {inCollections.length ? `컬렉션: ${inCollections.join(", ")}` : "컬렉션 없이 내 지도에 저장됨"}
          </p>
        )}
        {/* 직접 만든 장소의 공개 지도 제보 · 심사 상태 (#524). 해당 없으면 아무것도 그리지 않음 */}
        {saved && <SubmitPlaceHint saved={saved} from="place" className="mt-3" />}

        {saved && data.hasPersonalRecords && <MyRecord placeId={place.id} />}

        <MapView
          className="-mx-5 mt-5 h-48"
          // 장소를 가운데에 둡니다. 중심을 주지 않으면 기본 지역으로 열려 다른 지역 장소가 보이지 않습니다 (#573)
          center={place.location}
          metersPerPixel={2.4}
          markers={[{ id: place.id, position: place.location, title: place.name }]}
          selectedId={place.id}
        />
        <div className="mt-3 space-y-3">
          <section className="space-y-2">
            <SectionTitle>영업시간</SectionTitle>
            {data.weeklyHours.length === 0 ? <p className="text-sm text-ink-sub">영업시간 정보가 없어요.</p> : (
              <ul className="space-y-1 text-sm text-ink-sub">
                {data.weeklyHours.map((hours) => <li key={hours.dayOfWeek}>{"일월화수목금토"[hours.dayOfWeek]} · {hours.closed ? "휴무" : `${displayedTime(hours.openTime)}~${displayedTime(hours.closeTime)}`}</li>)}
              </ul>
            )}
          </section>
          {data.hoursExceptions.length > 0 && <section className="space-y-2">
            <SectionTitle>예외 영업시간</SectionTitle>
            <ul className="space-y-1 text-sm text-ink-sub">
              {data.hoursExceptions.map((hours) => <li key={hours.exceptionDate}>{hours.exceptionDate} · {hours.closed || hours.openTime === null || hours.closeTime === null ? "휴무" : `${displayedTime(hours.openTime)}~${displayedTime(hours.closeTime)}`}{hours.note && ` · ${hours.note}`}</li>)}
            </ul>
          </section>}
        </div>

        {discoveredFrom && (
          <Link href={routes.post(discoveredFrom.postId)} className="mt-6 flex gap-3 rounded-card bg-soft p-4">
            <Thumb src={discoveredFrom.imageUrl} alt="" className="size-14" />
            <div className="min-w-0 flex-1">
              <p className="text-[13px] font-bold">{saved?.source.label ?? `${discoveredFrom.authorUsername}님의 게시물에서 발견했어요`}</p>
              <p className="mt-1 flex gap-1 text-[13px] text-ink-sub">
                <Quote size={13} className="mt-0.5 shrink-0 text-primary-deep" />
                <span className="line-clamp-2">{discoveredFrom.quote}</span>
              </p>
              {data.relatedPostCount !== null && <p className="mt-1 text-[12px] text-ink-faint">관련 게시물 {data.relatedPostCount}개</p>}
            </div>
          </Link>
        )}

        {visits && <>
        <SectionTitle className="mt-6 mb-2">방문 기록</SectionTitle>
        {visits.length === 0 ? (
          <p className="text-[13px] text-ink-faint">아직 방문 기록이 없어요. 일정에 넣고 다녀온 뒤 기록해 보세요.</p>
        ) : (
          <ul className="space-y-1">
            {visits.map((v) => (
              <li key={v.planId}>
                <Link href={routes.plan(v.planId)} className="text-[13px]">
                  <span className="font-bold">{formatShortDate(v.date)}</span> <span className="text-ink-sub">{v.title}</span>
                </Link>
              </li>
            ))}
          </ul>
        )}
        </>}
      </div>
      {data.hasPersonalRecords && <BottomCta>
        <ButtonLink href={routes.newPlan([place.id])} block>
          일정에 추가
        </ButtonLink>
      </BottomCta>}
      <CollectionAddSheet open={collectionOpen} onClose={() => setCollectionOpen(false)} place={place} title="컬렉션에 담기" />
    </Screen>
  );
}

/** 저장한 장소에 남긴 나만의 기록: 태그. 내 사진은 맨 위 사진으로 보여 주고, 올리기 · 바꾸기는 내 지도 선택 관리에서 합니다 (#301) */
function MyRecord({ placeId }: { placeId: string }) {
  const { data: tags = [] } = usePlaceTags(placeId);
  return (
    <div className="mt-4 divide-y divide-line rounded-card border border-line">
      <Link href={routes.placeTags(placeId)} className="flex items-center gap-3 px-4 py-3">
        <Hash size={17} className="shrink-0 text-primary-deep" aria-hidden />
        <span className="shrink-0 text-[14px] font-bold">내 태그</span>
        <span className="min-w-0 flex-1 truncate text-right text-[13px] text-ink-sub">{tags.length ? tags.map((t) => `#${t}`).join(" ") : "추가하기"}</span>
        <ChevronRight size={16} className="text-ink-faint" />
      </Link>
    </div>
  );
}
