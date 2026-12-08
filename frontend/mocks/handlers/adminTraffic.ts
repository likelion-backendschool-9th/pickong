import { HttpError, type Route } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";

/** 유입 분석과 활성 재방문 mock (#466). 합계를 일별 값 하나에서 나눠 만들어 서로 어긋나지 않게 함 */
const DAY = 86_400_000;
const koreaDate = (at: number) => new Date(at + 9 * 3_600_000).toISOString().slice(0, 10);

/** 출처와 방문 비중. null 은 직접 방문 */
const SOURCES: { source: string | null; weight: number; convert: number }[] = [
  { source: null, weight: 40, convert: 0.05 },
  { source: "instagram.com", weight: 25, convert: 0.08 },
  { source: "naver.com", weight: 16, convert: 0.04 },
  { source: "google.com", weight: 10, convert: 0.03 },
  { source: "newsletter", weight: 6, convert: 0.12 },
  { source: "t.co", weight: 3, convert: 0.01 },
];

/** 합이 정확히 total 이 되게 비중대로 나눔. 남는 수는 앞에서부터 하나씩 */
function split(total: number, weights: number[], shift = 0): number[] {
  const sum = weights.reduce((a, b) => a + b, 0);
  const parts = weights.map((w) => Math.floor((total * w) / sum));
  let rest = total - parts.reduce((a, b) => a + b, 0);
  for (let i = 0; rest > 0; i = (i + 1) % parts.length, rest--) parts[(i + shift) % parts.length]++;
  return parts;
}

const wave = (base: number, i: number, days: number) => Math.round(base * (1 + 0.3 * Math.sin(i / 3) + i / days / 4));

export function inflow(days: number, now = Date.now()) {
  if (![7, 30, 90].includes(days)) throw new HttpError(400, "INVALID_INPUT", "기간을 확인해 주세요.");
  const weights = SOURCES.map((s) => s.weight);
  const daily = Array.from({ length: days }, (_, i) => {
    const visitors = wave(120, i, days);
    const parts = split(visitors, weights, i);
    return {
      date: koreaDate(now - (days - 1 - i) * DAY),
      visitors,
      bySource: Object.fromEntries(SOURCES.map((s, k) => [s.source ?? "", parts[k]])),
    };
  });
  // 같은 사람이 여러 날 오므로 기간의 방문자는 날마다의 합보다 적음
  const visitors = Math.round(daily.reduce((sum, d) => sum + d.visitors, 0) * 0.6);
  const byVisitors = split(visitors, weights);
  const signups = Math.round(visitors * 0.055);
  const bySignups = split(signups, SOURCES.map((s, k) => byVisitors[k] * s.convert));
  const previousVisitors = Math.round(visitors * 0.92);
  const previousParts = split(previousVisitors, weights, 2);
  return {
    days,
    from: koreaDate(now - (days - 1) * DAY),
    to: koreaDate(now),
    generatedAt: new Date(now).toISOString(),
    visitors,
    previousVisitors,
    signups,
    previousSignups: Math.round(signups * 0.85),
    sources: SOURCES.map((s, k) => ({ source: s.source, visitors: byVisitors[k], signups: bySignups[k], previousVisitors: previousParts[k] }))
      .sort((a, b) => b.visitors - a.visitors),
    daily,
  };
}

/** 이번 주 월요일(한국 시간)의 날짜 */
function mondayOf(at: number) {
  const kst = new Date(at + 9 * 3_600_000);
  const back = (kst.getUTCDay() + 6) % 7;
  return koreaDate(at - back * DAY);
}

export function retention(now = Date.now()) {
  const asOf = koreaDate(now - DAY);
  const daily = Array.from({ length: 30 }, (_, i) => {
    const members = wave(46, i, 30);
    return { date: koreaDate(now - (30 - i) * DAY), members, guests: wave(150, i, 30) };
  });
  const thisMonday = Date.parse(mondayOf(now));
  // 오래된 순 8개. 가장 최근 주(이번 주)는 아직 한 주도 지나지 않음
  const cohorts = Array.from({ length: 8 }, (_, i) => {
    const age = 7 - i;
    const size = [38, 52, 44, 61, 47, 55, 49, 34][i];
    const retained = Array.from({ length: age }, (_, k) => Math.round(size * 0.46 * 0.82 ** k));
    return { weekStart: new Date(thisMonday - age * 7 * DAY).toISOString().slice(0, 10), size, retained };
  });
  const members = daily.map((d) => d.members);
  return {
    generatedAt: new Date(now).toISOString(),
    asOf,
    dau: members[members.length - 1],
    wau: Math.round(members.slice(-7).reduce((a, b) => a + b, 0) * 0.55),
    mau: Math.round(members.reduce((a, b) => a + b, 0) * 0.3),
    daily,
    cohorts,
  };
}

const routes: Route[] = [
  { method: "GET", path: "/api/v1/admin/stats/inflow", handler: ({ query }) => inflow(Number(query.get("days") ?? 30)) },
  { method: "GET", path: "/api/v1/admin/stats/retention", handler: () => retention() },
  {
    method: "GET",
    path: "/api/v1/admin/stats/returning-engagement",
    handler: () => {
      const now = Date.now();
      return {
        from: koreaDate(now - 30 * DAY),
        to: koreaDate(now - DAY),
        status: "NOT_CONFIGURED",
        limited: false,
        pages: [],
      };
    },
  },
];

export const adminTrafficRoutes: Route[] = routes.map(requireAdmin);
