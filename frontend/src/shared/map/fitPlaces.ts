import { boundsOf, type LatLng, type LatLngBounds } from "@/shared/lib/geo";

export interface FitPlacesView {
  /** 지도를 처음 만들 때의 중심. 장소가 없으면 undefined(기본 지역) */
  center: LatLng | undefined;
  /** MapView의 focus. 장소가 바뀔 때(key)만 다시 맞춥니다. 장소가 없으면 null */
  focus: { key: string; position: LatLng; bounds?: LatLngBounds } | null;
}

/**
 * 장소들이 모두 보이게 MapView의 center · focus를 정합니다 (#573).
 * 처음 중심은 첫 장소이고, 위치가 2곳 이상이면 모두 담는 범위에 맞춥니다.
 * 장소가 1곳이거나 여러 곳이 모두 같은 위치(같은 건물 등)면 넓이가 0인 범위라 최대로 확대되므로 그곳으로만 옮깁니다.
 * key는 장소 id를 정렬해 이은 값이라, 장소를 넣거나 빼면 다시 맞추고 순서만 바꾸면 그대로 둡니다.
 */
export function fitPlaces(places: { id: string; location: LatLng }[]): FitPlacesView {
  if (places.length === 0) return { center: undefined, focus: null };
  const points = places.map((p) => p.location);
  const key = places
    .map((p) => p.id)
    .sort()
    .join(",");
  const spread = points.some((p) => p.lat !== points[0].lat || p.lng !== points[0].lng);
  const bounds = spread ? (boundsOf(points) ?? undefined) : undefined;
  return { center: points[0], focus: { key, position: points[0], bounds } };
}
