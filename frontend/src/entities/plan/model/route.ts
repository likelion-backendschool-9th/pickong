import type { LatLng } from "@/shared/lib/geo";
import type { RouteLeg } from "./types";

const same = (a: LatLng, b: LatLng) => a.lat === b.lat && a.lng === b.lng;

/**
 * 구간들의 경로를 이어 지도에 그릴 한 줄로 만듭니다(순수 함수). 구간이 맞닿는 점은 한 번만 넣습니다.
 * 구간이 없으면 빈 배열입니다.
 */
export function routePath(legs: RouteLeg[]): LatLng[] {
  const points: LatLng[] = [];
  for (const leg of legs) {
    for (const p of leg.path) {
      if (points.length === 0 || !same(points[points.length - 1], p)) points.push(p);
    }
  }
  return points;
}
