import type { Place, SavedPlace } from "@/entities/place";
import { matchPlaces } from "@/features/place-search";

/** 장소 고르기의 컬렉션 칩: 전체는 "ALL", 그 외에는 컬렉션 id */
export type PickerCollection = "ALL" | string;

/**
 * 장소 고르기 ‘내가 찜콩한 장소’ 탭의 목록 (#604).
 * 고른 컬렉션에 든 장소만 남기고(전체면 모두), 검색어로 이름 · 지역 · 주소 · 카테고리를 거릅니다.
 * exclude에 든 장소(위의 ‘최근 사용한 장소’에 이미 보이는 곳)는 빼서 같은 장소가 두 번 보이지 않게 합니다.
 * 순서는 저장 목록 순서 그대로입니다.
 */
export function pickableSavedPlaces(
  saved: SavedPlace[],
  collectionId: PickerCollection,
  query: string,
  exclude: ReadonlySet<string> = new Set(),
): Place[] {
  const inCollection = collectionId === "ALL" ? saved : saved.filter((s) => s.collectionIds.includes(collectionId));
  return matchPlaces(
    inCollection.map((s) => s.place),
    query,
  ).filter((p) => !exclude.has(p.id));
}
