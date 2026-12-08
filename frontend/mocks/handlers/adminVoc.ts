import { HttpError, type Route } from "../router.ts";
import { requireAdmin } from "./adminAuth.ts";

/** VOC(회원 문의) 분석 mock (#558). 합계를 날짜별 값 하나에서 나눠 만들어 서로 어긋나지 않게 함 */
const DAY = 86_400_000;
const koreaDate = (at: number) => new Date(at + 9 * 3_600_000).toISOString().slice(0, 10);

/** 유형과 접수 비중 */
const TYPES = [
  { type: "ACCOUNT", weight: 22 },
  { type: "PLACE", weight: 20 },
  { type: "CONTENT", weight: 14 },
  { type: "PAYMENT", weight: 34 },
  { type: "OTHER", weight: 10 },
] as const;

const ADMINS = ["운영 담당", "최고 관리자", "검수 담당"];
/** 유형별 평균 처리 시간(분). 결제가 가장 오래 걸리게 둠 */
const RESOLVE_MINUTES: Record<string, number> = { ACCOUNT: 180, PLACE: 480, CONTENT: 300, PAYMENT: 720, OTHER: 120 };

/** 용량(cap)을 넘지 않게 total 을 앞에서부터 하나씩 나눠 줌 */
function allocate(total: number, caps: number[]): number[] {
  const parts = caps.map(() => 0);
  let rest = total;
  while (rest > 0 && parts.some((p, i) => p < caps[i])) {
    for (let i = 0; i < parts.length && rest > 0; i++) {
      if (parts[i] < caps[i]) {
        parts[i]++;
        rest--;
      }
    }
  }
  return parts;
}

/** 합이 정확히 total 이 되게 비중대로 나눔. 남는 수는 앞에서부터 하나씩 */
function split(total: number, weights: number[], shift = 0): number[] {
  const sum = weights.reduce((a, b) => a + b, 0);
  const parts = weights.map((w) => Math.floor((total * w) / sum));
  let rest = total - parts.reduce((a, b) => a + b, 0);
  for (let i = 0; rest > 0; i = (i + 1) % parts.length, rest--) parts[(i + shift) % parts.length]++;
  return parts;
}

const perDay = (i: number) => Math.max(0, Math.round(5 + 3 * Math.sin(i / 2.5) + (i % 4 === 0 ? 2 : 0)));

function build(days: number, now: number) {
  const dates = Array.from({ length: days }, (_, i) => koreaDate(now - (days - 1 - i) * DAY));
  const counts = dates.map((_, i) => perDay(i));
  const daily = dates.map((date, i) => {
    const parts = split(counts[i], TYPES.map((t) => t.weight), i);
    return { date, byType: Object.fromEntries(TYPES.map((t, k) => [t.type, parts[k]]).filter(([, n]) => (n as number) > 0)) as Record<string, number> };
  });
  const total = counts.reduce((a, b) => a + b, 0);
  return { dates, daily, total };
}

export function inquiryStats(days: number, now = Date.now()) {
  if (![7, 30, 90].includes(days)) throw new HttpError(400, "INVALID_INPUT", "기간을 확인해 주세요.");
  const { dates, daily, total } = build(days, now);
  const counts = TYPES.map((t) => daily.reduce((sum, d) => sum + (d.byType[t.type] ?? 0), 0));

  // 취소는 약 8%, 접수 중은 가장 최근 문의 몇 건, 나머지는 처리 완료. 유형마다 접수 수를 넘지 않게 나눔
  const cancelled = Math.floor(total * 0.08);
  const pending = Math.min(total - cancelled, 4 + Math.floor(days / 30));
  const resolved = total - cancelled - pending;
  const cancelledBy = allocate(cancelled, counts);
  const pendingBy = allocate(pending, counts.map((c, i) => c - cancelledBy[i]));
  const previousTotal = Math.round(total * 0.88);
  const previousBy = split(previousTotal, [20, 22, 14, 24, 20], 1);
  const byType = TYPES.map((t, i) => {
    const resolvedBy = counts[i] - cancelledBy[i] - pendingBy[i];
    return {
      type: t.type,
      count: counts[i],
      previousCount: previousBy[i],
      resolved: resolvedBy,
      pending: pendingBy[i],
      cancelled: cancelledBy[i],
      avgResolveMinutes: resolvedBy > 0 ? RESOLVE_MINUTES[t.type] : null,
    };
  });
  const avgResolveMinutes = resolved > 0 ? byType.reduce((sum, t) => sum + (t.avgResolveMinutes ?? 0) * t.resolved, 0) / resolved : null;
  const adminParts = resolved > 0 ? split(resolved, [5, 3, 2]) : [0, 0, 0];
  const inquirers = total === 0 ? 0 : Math.max(1, Math.round(total * 0.7));
  const [within1h, within1d, within3d, over3d] = split(resolved, [20, 45, 25, 10]);
  const heatmap = Array.from({ length: 7 }, () => Array<number>(24).fill(0));
  dates.forEach((date, i) => {
    const weekday = (new Date(`${date}T12:00:00Z`).getUTCDay() + 6) % 7;
    const dailyCount = Object.values(daily[i].byType).reduce((sum, count) => sum + count, 0);
    const hours = split(dailyCount, [2, 3, 5, 4, 2], i);
    [9, 11, 14, 16, 20].forEach((hour, j) => { heatmap[weekday][hour] += hours[j]; });
  });

  return {
    days,
    from: dates[0],
    to: dates[dates.length - 1],
    generatedAt: new Date(now).toISOString(),
    total,
    previousTotal,
    byType,
    daily,
    status: { pending, resolved, cancelled },
    avgResolveMinutes,
    oldestPendingAt: pending > 0 ? new Date(now - 4 * DAY - 3 * 3_600_000).toISOString() : null,
    staleCount: Math.min(pending, 2),
    byAdmin: ADMINS.map((adminName, i) => ({ adminName, resolved: adminParts[i] })).filter((a) => a.resolved > 0),
    members: { inquirers, repeat: Math.floor(inquirers * 0.18) },
    resolveTimes: { within1h, within1d, within3d, over3d },
    heatmap,
  };
}

const routes: Route[] = [
  { method: "GET", path: "/api/v1/admin/stats/inquiries", handler: ({ query }) => inquiryStats(Number(query.get("days") ?? 30)) },
];

export const adminVocRoutes: Route[] = routes.map(requireAdmin);
