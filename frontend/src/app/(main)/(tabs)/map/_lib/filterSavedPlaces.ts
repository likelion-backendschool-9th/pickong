import type { PlaceCategory, SavedPlace, VisitStatus } from "@/entities/place";

export interface SavedPlaceFilter {
  query: string;
  collectionId: string | "ALL" | "NONE";
  category: PlaceCategory | "ALL";
  visit: VisitStatus | "ALL";
}

export const EMPTY_FILTER: SavedPlaceFilter = { query: "", collectionId: "ALL", category: "ALL", visit: "ALL" };

/** 전체 · 컬렉션 없음이 아니라 컬렉션 하나를 골랐는지 */
export const isCollectionSelected = (collectionId: SavedPlaceFilter["collectionId"]) =>
  collectionId !== "ALL" && collectionId !== "NONE";

/**
 * 내 지도와 저장 목록이 같은 조건으로 걸러 보도록 공통 함수로 둡니다.
 *
 * 컬렉션 하나를 골랐으면 그 컬렉션에 담긴 장소(collectionPlaceIds, 장소 공개 id)로 거릅니다.
 * 저장 장소 응답의 collectionIds는 백엔드가 아직 채우지 않아 늘 비어 있기 때문입니다 (#571).
 * 컬렉션에는 저장한 장소만 담기므로 담긴 장소는 모두 saved 안에 있습니다.
 * 담긴 장소를 아직 받지 못했으면(undefined) 아무것도 보여 주지 않습니다.
 */
export function filterSavedPlaces(
  saved: SavedPlace[],
  f: SavedPlaceFilter,
  collectionPlaceIds?: ReadonlySet<string>,
): SavedPlace[] {
  const q = f.query.replace(/\s+/g, "").toLowerCase();
  const inCollection = isCollectionSelected(f.collectionId);
  return saved.filter((s) => {
    if (q && !(s.place.name + s.place.region + s.place.address).replace(/\s+/g, "").toLowerCase().includes(q)) return false;
    if (f.collectionId === "NONE" && s.collectionIds.length > 0) return false;
    if (inCollection && !collectionPlaceIds?.has(s.place.id)) return false;
    if (f.category !== "ALL" && s.place.category !== f.category) return false;
    if (f.visit !== "ALL" && s.visitStatus !== f.visit) return false;
    return true;
  });
}
