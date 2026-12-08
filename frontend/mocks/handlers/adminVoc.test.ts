import { describe, expect, it } from "vitest";
import { inquiryStats } from "./adminVoc.ts";

const now = Date.parse("2026-12-06T03:00:00Z");
const sum = (values: number[]) => values.reduce((a, b) => a + b, 0);

describe("VOC 분석 mock", () => {
  it("기간의 마지막 날짜는 한국 시간 오늘이고 시작 날짜도 오늘을 포함한다", () => {
    const report = inquiryStats(7, now);
    expect(report.from).toBe("2026-11-30");
    expect(report.to).toBe("2026-12-06");
    expect(inquiryStats(7, Date.parse("2026-12-06T15:30:00Z")).to).toBe("2026-12-07");
  });
  it.each([7, 30, 90])("%i일: 유형, 상태, 일별, 관리자별 합이 서로 맞는다", (days) => {
    const report = inquiryStats(days, now);
    expect(report.daily).toHaveLength(days);
    expect(sum(report.byType.map((t) => t.count))).toBe(report.total);
    expect(report.status.pending + report.status.resolved + report.status.cancelled).toBe(report.total);
    expect(sum(report.daily.map((d) => sum(Object.values(d.byType))))).toBe(report.total);
    expect(sum(report.byAdmin.map((a) => a.resolved))).toBe(report.status.resolved);
    expect(sum(Object.values(report.resolveTimes))).toBe(report.status.resolved);
    expect(report.heatmap).toHaveLength(7);
    expect(report.heatmap.every((row) => row.length === 24)).toBe(true);
    expect(sum(report.heatmap.flat())).toBe(report.total);
    expect(report.staleCount).toBeLessThanOrEqual(report.status.pending);
    expect(sum(report.byType.map((t) => t.previousCount))).toBe(report.previousTotal);
    expect(sum(report.byType.map((t) => t.resolved))).toBe(report.status.resolved);
    expect(sum(report.byType.map((t) => t.pending))).toBe(report.status.pending);
    expect(sum(report.byType.map((t) => t.cancelled))).toBe(report.status.cancelled);
    for (const t of report.byType) {
      expect(t.resolved + t.pending + t.cancelled).toBe(t.count);
      expect(t.resolved).toBeGreaterThanOrEqual(0);
      expect(t.avgResolveMinutes === null).toBe(t.resolved === 0);
    }
    expect(report.members.repeat).toBeLessThanOrEqual(report.members.inquirers);
    expect(report.members.inquirers).toBeLessThanOrEqual(report.total);
  });

  it("유형은 5개를 모두 보내고 처리 완료가 없으면 평균 시간이 null이다", () => {
    const report = inquiryStats(7, now);
    expect(report.byType.map((t) => t.type)).toEqual(["ACCOUNT", "PLACE", "CONTENT", "PAYMENT", "OTHER"]);
    expect(report.avgResolveMinutes).not.toBeNull();
  });

  it("허용하지 않는 기간은 400", () => {
    expect(() => inquiryStats(10, now)).toThrow();
  });
});
