import type { Place, PlaceCategory, PlacesInBounds } from "@/entities/place";
import { DEFAULT_MAP_ZOOM } from "../../../_lib/mapSession";

export interface NearbyOptions {
  /** ‘저장한 곳만 보기’: 켜면 주변 장소와 묶음을 하나도 그리지 않습니다. */
  savedOnly: boolean;
  /** 저장한 모든 장소 id. 저장 핀과 겹치지 않게 주변 장소에서 뺍니다. */
  savedPlaceIds: Set<string>;
  category: PlaceCategory | "ALL";
  /** 고른 주변 장소. 지도를 옮겨 묶음에 들어가도 점을 유지합니다. */
  picked: Place | null;
  /** 검색에서 고른 장소 */
  focus: Place | null;
}

const NOTHING: PlacesInBounds = { places: [], clusters: [] };

/**
 * 출처가 SYSTEM인 장소를 그리기 시작하는 줌.
 * SYSTEM 장소는 수가 많아 묶으면 지도가 숫자 원으로 뒤덮이므로, 묶지 않고 기본 줌(동네 뷰) 이상일 때만 보여 줍니다.
 */
export const SYSTEM_PLACE_MIN_ZOOM = DEFAULT_MAP_ZOOM;

/** 이 줌에서 SYSTEM 장소를 그리는지 */
export const showsSystemPlaces = (zoom: number) => zoom >= SYSTEM_PLACE_MIN_ZOOM;

/**
 * 내 지도에 그릴 주변 장소(점)와 묶음(숫자 원). 저장 장소 핀은 따로 그립니다.
 * nearby는 SYSTEM이 아닌 장소(묶음 포함), systemPlaces는 묶지 않은 SYSTEM 장소입니다 (확대 전에는 빈 목록).
 */
export function nearbyToShow(
  nearby: PlacesInBounds,
  systemPlaces: readonly Place[],
  { savedOnly, savedPlaceIds, category, picked, focus }: NearbyOptions,
): PlacesInBounds {
  if (savedOnly) return NOTHING;
  const matches = (p: Place) => !savedPlaceIds.has(p.id) && (category === "ALL" || p.category === category);
  const places = [...nearby.places, ...systemPlaces].filter(matches);
  const has = (p: Place) => places.some((x) => x.id === p.id);
  if (picked && matches(picked) && !has(picked)) places.push(picked);
  if (focus && !savedPlaceIds.has(focus.id) && !has(focus)) places.push(focus);
  return { places, clusters: nearby.clusters };
}
