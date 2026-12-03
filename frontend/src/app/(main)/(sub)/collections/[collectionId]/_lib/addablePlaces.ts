/** 한 번에 담을 수 있는 장소 수 (백엔드 · mock의 MAX_PLACES_PER_ADD와 같음, 넘으면 400 TOO_MANY_PLACES) */
export const MAX_PLACES_PER_ADD = 100;

interface SavedPlaceLike {
  place: { id: string; name: string; region?: string | null };
}

/**
 * 컬렉션에 담을 수 있는 내 저장 장소: 이미 담긴 장소(장소 id)를 빼고, 검색어가 있으면 이름 · 지역으로 거릅니다.
 * 저장 장소의 collectionIds는 백엔드가 아직 채우지 않으므로 담긴 여부는 컬렉션 상세의 장소 목록으로 판단합니다.
 */
export function addablePlaces<T extends SavedPlaceLike>(saved: T[], inCollection: ReadonlySet<string>, query: string): T[] {
  const q = query.trim().toLowerCase();
  return saved.filter(
    (s) =>
      !inCollection.has(s.place.id) &&
      (!q || s.place.name.toLowerCase().includes(q) || (s.place.region ?? "").toLowerCase().includes(q)),
  );
}
