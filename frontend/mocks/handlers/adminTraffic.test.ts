import { describe, expect, it } from "vitest";
import { inflow, retention } from "./adminTraffic.ts";

const now = Date.parse("2026-12-06T03:00:00Z");
const sum = (values: number[]) => values.reduce((a, b) => a + b, 0);

describe("유입 분석 mock", () => {
  it.each([7, 30, 90])("%i일: 출처별 합이 방문자, 가입과 같고 일별 출처 합이 그날 방문자와 같다", (days) => {
    const report = inflow(days, now);
    expect(report.daily).toHaveLength(days);
    expect(sum(report.sources.map((s) => s.visitors))).toBe(report.visitors);
    expect(sum(report.sources.map((s) => s.signups))).toBe(report.signups);
    expect(sum(report.sources.map((s) => s.previousVisitors))).toBe(report.previousVisitors);
    for (const day of report.daily) expect(sum(Object.values(day.bySource))).toBe(day.visitors);
    for (const s of report.sources) expect(s.signups).toBeLessThanOrEqual(s.visitors);
  });

  it("기간의 방문자는 날마다의 합보다 적고, 출처는 방문자 많은 순", () => {
    const report = inflow(30, now);
    expect(report.visitors).toBeLessThan(sum(report.daily.map((d) => d.visitors)));
    const counts = report.sources.map((s) => s.visitors);
    expect(counts).toEqual([...counts].sort((a, b) => b - a));
    expect(report.sources.some((s) => s.source === null)).toBe(true);
    expect(report.to).toBe("2026-12-06");
  });

  it("정해진 기간 밖은 거절", () => {
    expect(() => inflow(10, now)).toThrow();
  });
});

describe("활성 재방문 mock", () => {
  it("활성 회원은 일간 ≤ 주간 ≤ 월간이고 기준일은 어제", () => {
    const report = retention(now);
    expect(report.asOf).toBe("2026-12-05");
    expect(report.dau).toBeLessThanOrEqual(report.wau);
    expect(report.wau).toBeLessThanOrEqual(report.mau);
    expect(report.daily).toHaveLength(30);
    expect(report.daily[report.daily.length - 1].date).toBe("2026-12-05");
  });

  it("가입 주는 오래된 순 월요일이고, 재방문은 가입자보다 적으며 지나지 않은 주는 비어 있다", () => {
    const { cohorts } = retention(now);
    expect(cohorts).toHaveLength(8);
    expect(cohorts[7].weekStart).toBe("2026-11-30");
    expect(cohorts[7].retained).toEqual([]);
    expect(cohorts[0].retained).toHaveLength(7);
    for (const c of cohorts) {
      expect(new Date(c.weekStart).getUTCDay()).toBe(1);
      for (const n of c.retained) expect(n).toBeLessThanOrEqual(c.size);
      expect(c.retained).toEqual([...c.retained].sort((a, b) => b - a));
    }
  });
});
