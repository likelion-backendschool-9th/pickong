/** 저장 여부를 찾는 데 쓰는 저장 장소 필드 (SavedPlace의 일부) */
type SavedPlaceRef = { place: { id: string }; copiedFromPlaceId: string | null };

/**
 * 이 장소를 내 지도에 저장했는지 찾습니다. 남이 공유한 내 장소를 가져오면 내 복제본이 저장되므로(#509),
 * 원래 게시물에 달린 장소(원본 id)도 그 복제본으로 찾습니다. 둘 다 있으면 그 장소 자체를 저장한 기록이 먼저입니다.
 */
export function findSavedPlace<T extends SavedPlaceRef>(
  saved: readonly T[] | undefined,
  placeId: string,
): T | undefined {
  if (!saved) return undefined;
  return saved.find((s) => s.place.id === placeId) ?? saved.find((s) => s.copiedFromPlaceId === placeId);
}

/** 장소 id → 저장 기록. 복제본은 원본 id로도 찾을 수 있게 넣고, 같은 id면 그 장소 자체를 저장한 기록이 이깁니다 */
export function savedPlacesByPlaceId<T extends SavedPlaceRef>(saved: readonly T[]): Map<string, T> {
  const byId = new Map<string, T>();
  for (const s of saved) {
    if (s.copiedFromPlaceId && !byId.has(s.copiedFromPlaceId)) byId.set(s.copiedFromPlaceId, s);
  }
  for (const s of saved) byId.set(s.place.id, s);
  return byId;
}
