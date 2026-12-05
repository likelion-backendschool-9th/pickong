import { estimateTravelMinutes, type LatLng } from "@/shared/lib/geo";
import type { PlanItem, RouteLeg } from "./types";

const same = (a: LatLng, b: LatLng) => a.lat === b.lat && a.lng === b.lng;

/**
 * 구간들의 경로를 이어 지도에 그릴 한 줄로 만듭니다(순수 함수). 구간이 맞닿는 점은 한 번만 넣습니다.
 * 구간이 없으면 빈 배열입니다.
 */
export function routePath(legs: { path: LatLng[] }[]): LatLng[] {
  const points: LatLng[] = [];
  for (const leg of legs) {
    for (const p of leg.path) {
      if (points.length === 0 || !same(points[points.length - 1], p)) points.push(p);
    }
  }
  return points;
}

export interface PlanRouteSegment {
  minutes: number;
  /** 저장한 실제 도보 구간이면 true, 아니면 직선 어림 */
  walked: boolean;
  path: LatLng[];
}

export interface PlanRoute {
  /** 이어지는 장소 사이 구간 (n곳이면 n-1개) */
  segments: PlanRouteSegment[];
  /** 지도에 그릴 한 줄 */
  path: LatLng[];
  totalMinutes: number;
  allWalked: boolean;
  anyWalked: boolean;
}

/**
 * 일정 화면의 동선(순수 함수, #418): 장소 사이마다 저장한 실제 도보 구간이 있으면 그 시간 · 길을, 없으면 직선 어림을 씁니다.
 * 화면에서 순서를 막 바꿔 서버 응답 전이면 구간이 거꾸로일 수 있어, 쌍이 같으면 뒤집어 씁니다.
 */
export function planRoute(items: PlanItem[], routeLegs: RouteLeg[]): PlanRoute {
  const segments = items.slice(1).map((to, i): PlanRouteSegment => {
    const from = items[i];
    const leg = routeLegs.find(
      (l) => (l.fromItemId === from.id && l.toItemId === to.id) || (l.fromItemId === to.id && l.toItemId === from.id),
    );
    if (leg) {
      return { minutes: leg.minutes, walked: true, path: leg.fromItemId === from.id ? leg.path : [...leg.path].reverse() };
    }
    return {
      minutes: estimateTravelMinutes(from.place.location, to.place.location),
      walked: false,
      path: [from.place.location, to.place.location],
    };
  });
  const path = segments.length > 0 ? routePath(segments) : items.map((i) => i.place.location);
  return {
    segments,
    path,
    totalMinutes: segments.reduce((sum, s) => sum + s.minutes, 0),
    allWalked: segments.length > 0 && segments.every((s) => s.walked),
    anyWalked: segments.some((s) => s.walked),
  };
}
