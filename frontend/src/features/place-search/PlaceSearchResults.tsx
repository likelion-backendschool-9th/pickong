"use client";

import { ChevronRight, MapPin } from "lucide-react";
import { categoryLabel, isSingleInitialConsonant, PLACE_SEARCH_TOO_SHORT_MESSAGE, type Place } from "@/entities/place";

/** 장소 목록 한 줄의 보조 설명: 지역 · 카테고리 (지역이 비면 카테고리만) */
export const placeMeta = (place: Place) => [place.region, categoryLabel(place.category)].filter(Boolean).join(" · ");

/**
 * 장소 전체 검색(/places/search) 결과: 자음 한 글자 안내 · 결과 없음 · 결과 목록 (#604 리뷰에서 공통화).
 * 검색어가 없으면 아무것도 그리지 않으므로, 그때 보여 줄 내용(최근 사용 장소 · 검색 안내)은 부르는 쪽이 둡니다.
 * 검색 요청(usePlaceSearch)도 부르는 쪽이 해서, 입력창 옆 로딩 표시에 같은 isFetching을 씁니다.
 *
 * @param query 디바운스한 검색어 (앞뒤 공백 제거)
 */
export function PlaceSearchResults({
  query,
  results,
  isFetching,
  onSelect,
}: {
  query: string;
  results: Place[] | undefined;
  isFetching: boolean;
  onSelect: (place: Place) => void;
}) {
  if (!query) return null;
  // 자음 한 글자(ㅂ)는 요청하지 않습니다 (#432)
  if (isSingleInitialConsonant(query)) return <p className="py-6 text-center text-[13px] text-ink-sub">{PLACE_SEARCH_TOO_SHORT_MESSAGE}</p>;
  if (results && results.length === 0 && !isFetching) {
    return <p className="py-6 text-center text-[13px] text-ink-sub">‘{query}’ 검색 결과가 없어요.</p>;
  }
  return (
    <>
      {results?.map((place) => (
        <PlaceResultRow key={place.id} place={place} meta={placeMeta(place)} onClick={() => onSelect(place)} />
      ))}
    </>
  );
}

/** 장소 고르기 목록의 한 줄: 이름과 보조 설명(지역 · 카테고리 등), 누르면 그 장소를 고름 */
export function PlaceResultRow({ place, meta, onClick }: { place: Place; meta: string; onClick: () => void }) {
  return (
    <button type="button" onClick={onClick} className="flex min-h-14 w-full items-center gap-3 py-2 text-left active:bg-fill">
      <MapPin size={18} strokeWidth={1.6} className="shrink-0 text-primary-deep" />
      <span className="min-w-0 flex-1">
        <span className="block truncate text-[14px] font-bold">{place.name}</span>
        <span className="block truncate text-[12px] text-ink-sub">{meta}</span>
      </span>
      <ChevronRight size={18} className="shrink-0 text-ink-faint" />
    </button>
  );
}
