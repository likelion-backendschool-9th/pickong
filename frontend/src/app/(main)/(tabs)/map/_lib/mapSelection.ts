import { findSavedPlace } from "@/entities/place";

/** 지도에서 고른 마커 id 중 공개 장소(내가 저장하지 않은 장소)에 붙는 앞부분. 내 저장 장소는 저장 기록 id를 그대로 씁니다 */
export const POI = "poi:";

/**
 * 공개 장소를 고른 채로 찜콩하면 그 장소는 공개 핀에서 빠지고 내 찜콩 핀이 됩니다 (#548).
 * 그때 선택을 내 저장 기록으로 옮겨 카드와 컬렉션 담기 시트가 닫히지 않게 합니다.
 * 옮길 선택이 없으면(공개 장소가 아니거나 아직 저장 전) null을 돌려줍니다.
 * 남의 장소를 저장해 복제본이 생겼어도 원본 id로 찾습니다 (#509).
 */
export function selectionAfterSave(
  selectedId: string | null,
  saved: readonly { id: string; place: { id: string }; copiedFromPlaceId: string | null }[] | undefined,
): string | null {
  if (!selectedId?.startsWith(POI)) return null;
  return findSavedPlace(saved, selectedId.slice(POI.length))?.id ?? null;
}
