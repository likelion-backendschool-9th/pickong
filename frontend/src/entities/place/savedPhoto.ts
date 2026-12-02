import type { Place, SavedPlace, SavedPlacePhoto } from "./model";

/** 화면에 보여 줄 저장 장소 사진: 내가 올린 사진(mine) 또는 장소 기본 사진(default) */
export interface DisplayPhoto {
  url: string;
  source: "mine" | "default";
}

/**
 * 내 사진이 있으면 내 사진, 없으면 장소 기본 사진(SYSTEM 장소 등), 둘 다 없으면 null (#292 · #301).
 * 기본 사진이 있어도 내 사진을 따로 올릴 수 있어서, 화면은 늘 내 사진을 먼저 보여 줍니다.
 */
export function displayPhoto(saved: { photo: SavedPlacePhoto | null; place: Pick<Place, "imageUrl"> }): DisplayPhoto | null {
  if (saved.photo) return { url: saved.photo.url, source: "mine" };
  if (saved.place.imageUrl) return { url: saved.place.imageUrl, source: "default" };
  return null;
}

/** 장소 사진 자리를 쓰는 기존 컴포넌트(PlaceListItem 등)에 넘길 장소: 사진만 화면에 보여 줄 사진으로 바꿉니다 */
export function placeWithDisplayPhoto(saved: Pick<SavedPlace, "photo" | "place">): Place {
  return { ...saved.place, imageUrl: displayPhoto(saved)?.url ?? null };
}
