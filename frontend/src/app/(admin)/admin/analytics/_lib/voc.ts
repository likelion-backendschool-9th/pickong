import type { Series } from "../../_components/charts";
import { percentOf } from "../../_lib/charts";
import type { VocReport, VocType, VocTypeStat } from "../_api/vocApi";

/** 방치로 보는 기준(일). 서버의 staleCount 와 같은 값이어야 하는 임시값 */
export const STALE_DAYS = 3;

export const TYPE_LABELS: Record<VocType, string> = {
  ACCOUNT: "계정",
  PLACE: "장소",
  CONTENT: "콘텐츠",
  PAYMENT: "결제",
  OTHER: "기타",
};

export const WEEKDAYS = ["월", "화", "수", "목", "금", "토", "일"];

/** 전체 최댓값을 기준으로 문의 수를 0부터 4까지 나눔 */
export function heatmapLevels(heatmap: number[][]): number[][] {
  const max = Math.max(0, ...heatmap.flat());
  return heatmap.map((row) => row.map((count) => max === 0 || count === 0 ? 0 : Math.ceil(count / max * 4)));
}

/** 접수가 가장 많은 칸. 같은 수면 앞 요일과 앞 시간을 선택 */
export function busiestSlot(heatmap: number[][]): { weekday: string; hour: number; count: number } | null {
  let best = { weekday: WEEKDAYS[0], hour: 0, count: 0 };
  heatmap.forEach((row, day) => row.forEach((count, hour) => {
    if (count > best.count) best = { weekday: WEEKDAYS[day], hour, count };
  }));
  return best.count > 0 ? best : null;
}

/** 모르는 유형은 기타로 보여 줌 */
export const typeLabel = (type: string): string => TYPE_LABELS[type as VocType] ?? TYPE_LABELS.OTHER;

/** 분 단위를 사람이 읽는 말로. 처리한 문의가 없으면 - */
export function formatMinutes(minutes: number | null): string {
  if (minutes === null || !Number.isFinite(minutes) || minutes < 0) return "-";
  const total = Math.round(minutes);
  if (total < 60) return `${total}분`;
  if (total < 1440) {
    const rest = total % 60;
    return rest === 0 ? `${Math.floor(total / 60)}시간` : `${Math.floor(total / 60)}시간 ${rest}분`;
  }
  const hours = Math.floor((total % 1440) / 60);
  return hours === 0 ? `${Math.floor(total / 1440)}일` : `${Math.floor(total / 1440)}일 ${hours}시간`;
}

/** 처리율: 처리 완료 ÷ (접수 - 취소). 처리할 문의가 없으면 null */
export function resolveRate(status: VocReport["status"]): number | null {
  const base = status.pending + status.resolved;
  return base === 0 ? null : Math.round((status.resolved / base) * 1000) / 10;
}

/** 유형 순서: 많은 순. 같으면 계약의 유형 순서 */
export function rankedTypes(byType: VocReport["byType"]): VocReport["byType"] {
  const order = Object.keys(TYPE_LABELS);
  return [...byType].sort((a, b) => b.count - a.count || order.indexOf(a.type) - order.indexOf(b.type));
}

/**
 * 일별 면 차트용 층. 순서는 rankedTypes 와 같아 도넛과 같은 색이 됨
 * 색을 주는 층은 max 개이고 나머지는 하나로 접음
 */
export function typeSeries(daily: VocReport["daily"], byType: VocReport["byType"], max = 5): Series[] {
  const ranked = rankedTypes(byType);
  const kept = ranked.slice(0, max);
  const rest = ranked.slice(max);
  const layers: Series[] = kept.map((t) => ({ label: typeLabel(t.type), values: daily.map((d) => d.byType[t.type] ?? 0) }));
  if (rest.length > 0) {
    layers.push({ label: "기타", other: true, values: daily.map((d) => rest.reduce((sum, t) => sum + (d.byType[t.type] ?? 0), 0)) });
  }
  return layers;
}

/** 서버 숫자가 서로 맞는지 확인. 어긋난 항목 이름을 돌려줌 */
export function verifyVoc(report: VocReport): string[] {
  const failures: string[] = [];
  const typeSum = report.byType.reduce((sum, t) => sum + t.count, 0);
  const statusSum = report.status.pending + report.status.resolved + report.status.cancelled;
  const dailySum = report.daily.reduce((sum, d) => sum + Object.values(d.byType).reduce((a, b) => a + (b ?? 0), 0), 0);
  const adminSum = report.byAdmin.reduce((sum, a) => sum + a.resolved, 0);
  const timeSum = Object.values(report.resolveTimes).reduce((sum, count) => sum + count, 0);
  const heatmapSum = report.heatmap.flat().reduce((sum, count) => sum + count, 0);
  if (typeSum !== report.total) failures.push("유형별 합계와 접수 수");
  if (statusSum !== report.total) failures.push("상태별 합계와 접수 수");
  if (dailySum !== report.total) failures.push("일별 합계와 접수 수");
  if (adminSum !== report.status.resolved) failures.push("관리자별 처리 합계와 처리 완료 수");
  if (timeSum !== report.status.resolved) failures.push("처리 시간 구간 합계와 처리 완료 수");
  if (report.heatmap.length !== 7 || report.heatmap.some((row) => row.length !== 24)) failures.push("요일별 시간대 크기");
  if (heatmapSum !== report.total) failures.push("요일별 시간대 합계와 접수 수");
  if (report.daily.length !== report.days) failures.push("일별 날짜 수와 기간");
  if (report.byType.reduce((sum, t) => sum + t.previousCount, 0) !== report.previousTotal) failures.push("유형별 앞 기간 합계와 앞 기간 접수 수");
  if (report.byType.some((t) => t.resolved + t.pending + t.cancelled !== t.count)) failures.push("유형별 처리 상태 합계와 접수 수");
  if (report.members.repeat > report.members.inquirers || report.members.inquirers > report.total) failures.push("문의한 회원 수");
  return failures;
}

/** 가장 오래 기다린 문의가 며칠째인지(내림). 기준 시각보다 미래이거나 값이 이상하면 0 */
export function waitingDays(oldestPendingAt: string | null, generatedAt: string): number {
  if (!oldestPendingAt) return 0;
  const diff = Date.parse(generatedAt) - Date.parse(oldestPendingAt);
  return Number.isFinite(diff) && diff > 0 ? Math.floor(diff / 86_400_000) : 0;
}

/** 문의한 회원 중 두 번 이상 문의한 회원의 비율. 문의한 회원이 없으면 null */
export const repeatRate = (members: VocReport["members"]): number | null => percentOf(members.repeat, members.inquirers);

/** 문의한 회원 한 명당 평균 문의 수(소수 첫째 자리). 문의한 회원이 없으면 null */
export function perMember(total: number, inquirers: number): number | null {
  return inquirers === 0 ? null : Math.round((total / inquirers) * 10) / 10;
}

/** 접수 중 취소된 비율. 접수가 없으면 null */
export const cancelRate = (status: VocReport["status"]): number | null =>
  percentOf(status.cancelled, status.pending + status.resolved + status.cancelled);

/** 유형별 처리율: 처리 완료 ÷ (접수 - 취소). 처리할 문의가 없으면 null */
export const typeResolveRate = (t: Pick<VocTypeStat, "resolved" | "pending">): number | null => resolveRate({ pending: t.pending, resolved: t.resolved, cancelled: 0 });

/** 비율 비교에 필요한 최소 표본. 이보다 적으면 우연일 수 있어 문장으로 단정하지 않음 */
export const MIN_SAMPLE = 3;
/** 회원 수가 이보다 적으면 재문의 비율은 참고만 하라고 덧붙임 */
export const SMALL_MEMBERS = 10;

/** 한눈에 보기 문장. 데이터가 말해 주는 것만 쓰고, 표본이 적으면 비교하지 않음 */
export function summarize(report: VocReport): string[] {
  if (report.total === 0) return [];
  const lines: string[] = [];
  const ranked = rankedTypes(report.byType);
  const top = ranked[0];
  if (top && top.count > 0) {
    lines.push(`${typeLabel(top.type)} 문의가 가장 많아요. 전체의 ${percentOf(top.count, report.total)}%, ${top.count.toLocaleString()}건이에요.`);
  }

  // 앞 기간보다 가장 많이 늘어난 유형
  if (report.previousTotal > 0) {
    const rising = [...report.byType].filter((t) => t.count > t.previousCount).sort((a, b) => b.count - b.previousCount - (a.count - a.previousCount))[0];
    if (rising) {
      const added = rising.count - rising.previousCount;
      const rate = rising.previousCount >= MIN_SAMPLE ? ` (${percentOf(added, rising.previousCount)}%)` : "";
      lines.push(`${typeLabel(rising.type)} 문의가 앞 기간보다 ${added.toLocaleString()}건 늘었어요${rate}.`);
    } else {
      lines.push("앞 기간보다 늘어난 유형이 없어요.");
    }
  }

  // 처리가 가장 오래 걸리는 유형. 비교할 유형이 둘 이상일 때만
  const comparable = report.byType.filter((t) => t.resolved >= MIN_SAMPLE && t.avgResolveMinutes !== null);
  if (comparable.length >= 2) {
    const slowest = [...comparable].sort((a, b) => (b.avgResolveMinutes ?? 0) - (a.avgResolveMinutes ?? 0))[0];
    lines.push(`처리 시간이 가장 긴 유형은 ${typeLabel(slowest.type)} 문의예요. 평균 ${formatMinutes(slowest.avgResolveMinutes)}이 걸려요.`);
  }

  const { inquirers, repeat } = report.members;
  const busiest = busiestSlot(report.heatmap);
  if (report.total >= MIN_SAMPLE && busiest && busiest.count >= MIN_SAMPLE) {
    lines.push(`문의가 가장 많이 몰리는 때는 ${busiest.weekday}요일 ${busiest.hour}시예요.`);
  }
  if (report.resolveTimes.over3d > 0) {
    lines.push(`3일 넘게 걸린 문의가 ${report.resolveTimes.over3d.toLocaleString()}건(${percentOf(report.resolveTimes.over3d, report.status.resolved)}%)이에요.`);
  }
  if (inquirers > 0) {
    const note = inquirers < SMALL_MEMBERS ? " 회원 수가 적어 참고만 하세요." : "";
    lines.push(`문의한 회원 ${inquirers.toLocaleString()}명 중 ${repeat.toLocaleString()}명(${repeatRate(report.members)}%)이 두 번 이상 문의했어요.${note}`);
  }
  return lines;
}
