import { DIRECT, type InflowReport, type RetentionReport } from "../_api/trafficApi";
import type { Series } from "../../_components/charts";

/** 유입 분석과 활성 재방문 화면의 계산. 서버 숫자를 다시 만들지 않고 비율과 일치 여부만 다룸 */

/** 소수 첫째 자리까지의 백분율. 나눌 값이 없으면 null */
export function percent(part: number, whole: number): number | null {
  return whole > 0 ? Math.round((part / whole) * 1000) / 10 : null;
}

export const formatPercent = (value: number | null) => (value === null ? "-" : `${value}%`);

export const sourceLabel = (source: string | null) => (source ? source : "직접 방문 (출처 없음)");

/** 고착도: 한 달 동안 온 회원 중 하루에 오는 비율 */
export const stickiness = (dau: number, mau: number) => percent(dau, mau);

/** 선택한 출처의 일별 방문자 수. 출처를 고르지 않으면(undefined) 전체 */
export function dailySeries(daily: InflowReport["daily"], source?: string) {
  return daily.map((d) => ({ date: d.date, count: source === undefined ? d.visitors : (d.bySource[source] ?? 0) }));
}

/**
 * 날마다 출처별 방문자를 차트용 층으로 묶음. 방문자가 많은 출처 max개는 따로, 나머지는 기타 하나로.
 * 순서는 sources(방문자 많은 순)와 같아서 도넛과 같은 색이 됨
 */
export function foldSeries(daily: InflowReport["daily"], sources: InflowReport["sources"], max = 4): Series[] {
  const ranked = [...sources].sort((a, b) => b.visitors - a.visitors);
  const kept = ranked.slice(0, max);
  const rest = ranked.slice(max);
  const layers: Series[] = kept.map((s) => ({ label: sourceLabel(s.source), values: daily.map((d) => d.bySource[s.source ?? DIRECT] ?? 0) }));
  if (rest.length > 0) {
    const keys = rest.map((s) => s.source ?? DIRECT);
    layers.push({ label: rest.length === 1 ? sourceLabel(rest[0].source) : "기타", other: true, values: daily.map((d) => keys.reduce((sum, key) => sum + (d.bySource[key] ?? 0), 0)) });
  }
  return layers;
}

/** 가입 k+1주째 평균 재방문율. 그 주가 이미 지난 주(코호트)만 가입자 수로 가중해 계산 */
export function averageRetention(cohorts: RetentionReport["cohorts"], k: number): { rate: number | null; kept: number; size: number } {
  const done = cohorts.filter((c) => c.retained[k] !== undefined);
  const size = done.reduce((sum, c) => sum + c.size, 0);
  const kept = done.reduce((sum, c) => sum + c.retained[k], 0);
  return { rate: percent(kept, size), kept, size };
}

/** 회원과 비로그인 방문 합계 */
export function visitSplit(daily: RetentionReport["daily"]) {
  const members = daily.reduce((sum, d) => sum + d.members, 0);
  const guests = daily.reduce((sum, d) => sum + d.guests, 0);
  return { members, guests, memberShare: percent(members, members + guests) };
}

/** 가입 주 표시. 월요일 날짜로 부르고 월과 일만 보임 */
export const weekLabel = (weekStart: string) => `${weekStart.slice(5, 7)}월 ${weekStart.slice(8)}일 주`;

/** 서버 숫자끼리 맞지 않는 곳. 비어 있으면 일치 */
export function verifyInflow(report: InflowReport): string[] {
  const failures: string[] = [];
  const sum = (values: number[]) => values.reduce((a, b) => a + b, 0);
  if (sum(report.sources.map((s) => s.visitors)) !== report.visitors) failures.push("출처별 방문자의 합");
  if (sum(report.sources.map((s) => s.signups)) !== report.signups) failures.push("출처별 가입의 합");
  const broken = report.daily.filter((d) => sum(Object.values(d.bySource)) !== d.visitors).map((d) => d.date);
  if (broken.length > 0) failures.push(`일별 출처 합이 방문자와 다른 날 ${broken.length}일`);
  return failures;
}

export function verifyRetention(report: RetentionReport): string[] {
  const failures: string[] = [];
  if (!(report.dau <= report.wau && report.wau <= report.mau)) failures.push("일간, 주간, 월간 활성 회원의 크기 순서");
  const broken = report.cohorts.filter((c) => c.retained.some((n) => n < 0 || n > c.size)).length;
  if (broken > 0) failures.push(`가입자보다 재방문이 많은 주 ${broken}개`);
  return failures;
}
