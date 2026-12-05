import { describe, expect, it } from "vitest";
import type { UsageTrend } from "../_api/operationsApi";
import { changeRate, previousTotal, total, waitingDays } from "./Usage";

const day = { date: "2026-12-04", visitors: 3, signups: 1, feeds: 2, likes: 5, comments: 4, feedBookmarks: 1, placeSaves: 2 };
const trend: UsageTrend = {
  days: 7,
  daily: [day, day],
  previous: { visitors: 4, signups: 0, feeds: 1, likes: 2, comments: 2, feedBookmarks: 0, placeSaves: 0 },
  activation: { signups: 1, savedPlace: 1, posted: 0 },
  waiting: { oldestReportAt: null, oldestSubmissionAt: null },
  ai: { runs: 0, failures: 0, costUsd: 0, previousCostUsd: 0 },
};

describe("대시보드 기간 계산", () => {
  it("여러 지표를 기간 전체로 더한다", () => {
    expect(total(trend, ["likes", "comments"])).toBe(18);
    expect(previousTotal(trend, ["likes", "comments"])).toBe(4);
    expect(total(undefined, ["likes"])).toBeUndefined();
  });

  it("앞 기간이 0이면 증감률을 만들지 않는다", () => {
    expect(changeRate(6, 4)).toBe(50);
    expect(changeRate(2, 4)).toBe(-50);
    expect(changeRate(6, 0)).toBeNull();
    expect(changeRate(undefined, 4)).toBeNull();
  });

  it("기다린 날 수는 꽉 찬 날만 세고, 대기가 없으면 null", () => {
    const now = Date.parse("2026-12-04T12:00:00Z");
    expect(waitingDays("2026-12-01T00:00:00Z", now)).toBe(3);
    expect(waitingDays("2026-12-04T01:00:00Z", now)).toBe(0);
    expect(waitingDays(null, now)).toBeNull();
  });
});
