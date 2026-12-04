/**
 * 일정 동선 추천 (#395). 백엔드 VisitOrderOptimizer · StraightLineEstimator와 같은 규칙입니다(common 5.19).
 * - 이동 시간: 직선거리 × 1.3, 2km까지 걷기(분당 75m, 최소 3분), 그보다 멀면 12분 + 분당 333m
 * - 1번 장소는 옮기지 않고(1번의 시간은 따지지 않음), 고정 시간이 있는 장소끼리는 시간 순서(같으면 지금 순서)를 지킵니다
 * - 지금 순서가 고정 시간 순서를 어겼으면 이동이 더 길어져도 추천합니다(improved: true)
 * - 옮길 장소가 12곳 이하면 모든 경우를 따지고(비트마스크 DP), 많으면 가까운 곳부터 고릅니다(백엔드는 여기에 개선 단계가 더 있음)
 */

export interface RouteStop {
  id: string;
  lat: number;
  lng: number;
  fixedTime: string | null;
}

export interface RouteSuggestion {
  itemIds: string[];
  currentMinutes: number;
  suggestedMinutes: number;
  improved: boolean;
  estimated: boolean;
  /** mock에는 카카오가 없어 하루 제한(#416)도 없습니다 */
  walkingLimited: boolean;
}

const EXACT_LIMIT = 12;

function distanceMeters(a: RouteStop, b: RouteStop) {
  const R = 6_371_000;
  const toRad = (d: number) => (d * Math.PI) / 180;
  const dLat = toRad(b.lat - a.lat);
  const dLng = toRad(b.lng - a.lng);
  const h = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a.lat)) * Math.cos(toRad(b.lat)) * Math.sin(dLng / 2) ** 2;
  return 2 * R * Math.asin(Math.sqrt(h));
}

export function estimateMinutes(a: RouteStop, b: RouteStop): number {
  const meters = distanceMeters(a, b) * 1.3;
  return meters <= 2000 ? Math.max(3, Math.round(meters / 75)) : Math.round(12 + meters / 333);
}

const total = (order: number[], t: number[][]) => order.reduce((sum, v, k) => (k === 0 ? 0 : sum + t[order[k - 1]][v]), 0);

/** 자리 k보다 먼저 가야 하는 자리들의 비트(자리 j는 j-1번 비트) */
function mustFollow(stops: RouteStop[]): number[] {
  return stops.map((s, k) => {
    if (k === 0 || !s.fixedTime) return 0;
    let bits = 0;
    stops.forEach((o, j) => {
      if (j !== 0 && j !== k && o.fixedTime && (o.fixedTime < s.fixedTime! || (o.fixedTime === s.fixedTime && j < k))) bits |= 1 << (j - 1);
    });
    return bits;
  });
}

function exact(t: number[][], before: number[]): number[] {
  const m = t.length - 1;
  const full = (1 << m) - 1;
  const dp = Array.from({ length: 1 << m }, () => new Array<number>(m).fill(Infinity));
  const parent = Array.from({ length: 1 << m }, () => new Array<number>(m).fill(-1));
  for (let v = 0; v < m; v++) if (before[v + 1] === 0) dp[1 << v][v] = t[0][v + 1];
  for (let mask = 1; mask <= full; mask++) {
    for (let v = 0; v < m; v++) {
      if (dp[mask][v] === Infinity) continue;
      for (let w = 0; w < m; w++) {
        const bit = 1 << w;
        if (mask & bit || before[w + 1] & ~mask) continue;
        const next = dp[mask][v] + t[v + 1][w + 1];
        if (next < dp[mask | bit][w]) {
          dp[mask | bit][w] = next;
          parent[mask | bit][w] = v;
        }
      }
    }
  }
  let last = 0;
  for (let v = 1; v < m; v++) if (dp[full][v] < dp[full][last]) last = v;
  const order: number[] = [];
  for (let v = last, mask = full; v !== -1; ) {
    order.push(v + 1);
    const prev = parent[mask][v];
    mask &= ~(1 << v);
    v = prev;
  }
  return [0, ...order.reverse()];
}

function nearest(t: number[][], before: number[]): number[] {
  const order = [0];
  let visited = 0;
  while (order.length < t.length) {
    const current = order[order.length - 1];
    let best = -1;
    for (let w = 1; w < t.length; w++) {
      if (visited & (1 << (w - 1)) || before[w] & ~visited) continue;
      if (best === -1 || t[current][w] < t[current][best]) best = w;
    }
    order.push(best);
    visited |= 1 << (best - 1);
  }
  return order;
}

function respectsFixedOrder(order: number[], before: number[]): boolean {
  let visited = 0;
  for (const place of order.slice(1)) {
    if (before[place] & ~visited) return false;
    visited |= 1 << (place - 1);
  }
  return true;
}

export function suggestRoute(stops: RouteStop[]): RouteSuggestion {
  const t = stops.map((a, i) => stops.map((b, j) => (i === j ? 0 : estimateMinutes(a, b))));
  const current = stops.map((_, i) => i);
  const currentMinutes = total(current, t);
  if (stops.length <= 2) return { itemIds: stops.map((s) => s.id), currentMinutes, suggestedMinutes: currentMinutes, improved: false, estimated: true, walkingLimited: false };
  const before = mustFollow(stops);
  const best = stops.length - 1 <= EXACT_LIMIT ? exact(t, before) : nearest(t, before);
  const suggestedMinutes = total(best, t);
  const improved = !respectsFixedOrder(current, before) || suggestedMinutes < currentMinutes;
  return {
    itemIds: (improved ? best : current).map((i) => stops[i].id),
    currentMinutes,
    suggestedMinutes: improved ? suggestedMinutes : currentMinutes,
    improved,
    estimated: true,
    walkingLimited: false,
  };
}

export interface RouteLeg {
  fromItemId: string;
  toItemId: string;
  minutes: number;
  meters: number;
  estimated: boolean;
  path: { lat: number; lng: number }[];
}

/**
 * 동선 구간 (#405). 백엔드는 2km 이하 구간을 카카오맵 도보 경로로 구하지만, mock에는 카카오가 없어 모든 구간이 직선 어림
 * (경로는 출발 · 도착 두 점, estimated: true)입니다. 키 없이 띄운 백엔드와 같은 결과입니다.
 */
export function routeLegs(stops: RouteStop[]): { legs: RouteLeg[]; totalMinutes: number; estimated: boolean } {
  const legs = stops.slice(1).map((to, i) => {
    const from = stops[i];
    return {
      fromItemId: from.id,
      toItemId: to.id,
      minutes: estimateMinutes(from, to),
      meters: Math.round(distanceMeters(from, to) * 1.3),
      estimated: true,
      path: [
        { lat: from.lat, lng: from.lng },
        { lat: to.lat, lng: to.lng },
      ],
    };
  });
  return { legs, totalMinutes: legs.reduce((sum, leg) => sum + leg.minutes, 0), estimated: legs.length > 0 };
}
