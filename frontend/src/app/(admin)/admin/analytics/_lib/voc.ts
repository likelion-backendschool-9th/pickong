import type { Series } from "../../_components/charts";
import type { VocReport, VocType } from "../_api/vocApi";

/** 방치로 보는 기준(일). 서버의 staleCount 와 같은 값이어야 하는 임시값 */
export const STALE_DAYS = 3;

export const TYPE_LABELS: Record<VocType, string> = {
  ACCOUNT: "계정",
  PLACE: "장소",
  CONTENT: "콘텐츠",
  PAYMENT: "결제",
  OTHER: "기타",
};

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
  if (typeSum !== report.total) failures.push("유형별 합계와 접수 수");
  if (statusSum !== report.total) failures.push("상태별 합계와 접수 수");
  if (dailySum !== report.total) failures.push("일별 합계와 접수 수");
  if (adminSum !== report.status.resolved) failures.push("관리자별 처리 합계와 처리 완료 수");
  if (report.daily.length !== report.days) failures.push("일별 날짜 수와 기간");
  return failures;
}

/** 가장 오래 기다린 문의가 며칠째인지(내림). 기준 시각보다 미래이거나 값이 이상하면 0 */
export function waitingDays(oldestPendingAt: string | null, generatedAt: string): number {
  if (!oldestPendingAt) return 0;
  const diff = Date.parse(generatedAt) - Date.parse(oldestPendingAt);
  return Number.isFinite(diff) && diff > 0 ? Math.floor(diff / 86_400_000) : 0;
}
