import { savedPlacesByPlaceId, type SaveResult } from "@/entities/place";

/** 같은 장소가 여러 사진에 연결돼 있어도 한 번만 저장합니다. */
export function uniquePlaceIds(ids: (string | null | undefined)[]): string[] {
  return [...new Set(ids.filter((id): id is string => !!id))];
}

/** 저장 결과 문구. 새로 저장한 장소와 이미 내 지도에 있던 장소를 구분합니다. 컬렉션 담기는 저장 뒤 따로 합니다(#548). */
export function describeSaveResult(result: SaveResult): { message: string; detail: string } {
  const created = result.createdPlaceIds.length;
  const linked = result.linkedPlaceIds.length;
  const total = created + linked;
  const parts = [created > 0 && `새로 저장 ${created}곳`, linked > 0 && `이미 저장된 장소 ${linked}곳`].filter(Boolean);
  return {
    message: total === 1 ? (created ? "내 지도에 저장했어요" : "이미 내 지도에 있어요") : `장소 ${total}곳 저장 완료`,
    detail: parts.join(" · "),
  };
}

/**
 * 컬렉션 담기(POST /collections/{id}/items)에 보낼 장소 id (#548).
 * 컬렉션 API는 내가 저장한 장소의 id만 받습니다. 남이 공유한 내 장소를 저장하면 내 복제본이 저장되므로(#509),
 * 화면이 가진 원래 장소 id를 내 저장 기록의 장소 id로 바꿉니다. 저장 기록이 없는 장소는 빼고, 같은 장소는 한 번만 넣습니다.
 */
export function collectionPlaceIds(
  saved: readonly { place: { id: string }; copiedFromPlaceId: string | null }[],
  placeIds: readonly string[],
): string[] {
  const byId = savedPlacesByPlaceId(saved);
  return uniquePlaceIds(placeIds.map((id) => byId.get(id)?.place.id));
}
