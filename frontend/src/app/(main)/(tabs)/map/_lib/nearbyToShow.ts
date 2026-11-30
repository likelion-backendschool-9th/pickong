import type { MapPlace, Place, PlaceCategory, PlacesInBounds } from "@/entities/place";
import { DEFAULT_MAP_ZOOM } from "../../../_lib/mapSession";

export interface NearbyOptions {
  /** ‘저장한 곳만 보기’: 켜면 주변 장소와 묶음을 하나도 그리지 않습니다. */
  savedOnly: boolean;
  /** 저장한 모든 장소 id. 저장 핀과 겹치지 않게 주변 장소에서 뺍니다. */
  savedPlaceIds: Set<string>;
  category: PlaceCategory | "ALL";
  /** 고른 주변 장소. 지도를 옮기거나 축소해도 점을 유지합니다. */
  picked: PickedPlace | null;
  /** 검색에서 고른 장소 */
  focus: Place | null;
}

/** 고른 주변 장소와, 고를 때 SYSTEM 장소였는지 (축소해 SYSTEM 목록에서 빠져도 같은 모습으로 남깁니다) */
export interface PickedPlace {
  place: MapPlace;
  system: boolean;
}

/** 그릴 주변 장소 · 묶음과, 그중 카테고리 핀으로 그릴 SYSTEM 장소 id */
export interface NearbyToShow extends PlacesInBounds {
  systemIds: ReadonlySet<string>;
}

const NOTHING: NearbyToShow = { places: [], clusters: [], systemIds: new Set() };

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
  systemPlaces: readonly MapPlace[],
  { savedOnly, savedPlaceIds, category, picked, focus }: NearbyOptions,
): NearbyToShow {
  if (savedOnly) return NOTHING;
  const matches = (p: MapPlace) => !savedPlaceIds.has(p.id) && (category === "ALL" || p.category === category);
  const system = systemPlaces.filter(matches);
  const places = [...nearby.places.filter(matches), ...system];
  const systemIds = new Set(system.map((p) => p.id));
  const has = (p: MapPlace) => places.some((x) => x.id === p.id);
  if (picked && matches(picked.place) && !has(picked.place)) {
    places.push(picked.place);
    if (picked.system) systemIds.add(picked.place.id);
  }
  if (focus && !savedPlaceIds.has(focus.id) && !has(focus)) places.push(focus);
  return { places, clusters: nearby.clusters, systemIds };
}
