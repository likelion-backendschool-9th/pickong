import type { Report } from "../../_api/adminApi";

export interface ReportListFilter {
  /** 빈 문자열이면 전체 */
  targetType: string;
  reason: string;
  order: "newest" | "oldest" | "most";
}

const key = (report: Report) => `${report.targetType}:${report.targetId}`;

/** 같은 대상에 들어온 신고 수. 지금 불러온 상태(대기 또는 처리 완료) 안에서 셈 */
export function sameTargetCounts(reports: Report[]) {
  const counts = new Map<string, number>();
  for (const report of reports) counts.set(key(report), (counts.get(key(report)) ?? 0) + 1);
  return (report: Report) => counts.get(key(report)) ?? 0;
}

/** 걸러서 정렬. most는 같은 대상 신고가 많은 순이고, 같으면 오래된 순 */
export function arrangeReports(reports: Report[], filter: ReportListFilter) {
  const count = sameTargetCounts(reports);
  const time = (report: Report) => Date.parse(report.createdAt);
  return reports
    .filter((r) => (!filter.targetType || r.targetType === filter.targetType) && (!filter.reason || r.reason === filter.reason))
    .sort((a, b) =>
      filter.order === "newest" ? time(b) - time(a)
        : filter.order === "oldest" ? time(a) - time(b)
          : count(b) - count(a) || time(a) - time(b));
}
