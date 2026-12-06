import { describe, expect, it } from "vitest";
import type { InflowReport, RetentionReport } from "../_api/trafficApi";
import { dailySeries, formatPercent, percent, sourceLabel, stickiness, verifyInflow, verifyRetention, visitSplit, weekLabel } from "./traffic";

const inflow = (patch: Partial<InflowReport> = {}): InflowReport => ({
  days: 7, from: "2026-11-30", to: "2026-12-06", generatedAt: "2026-12-06T01:00:00Z",
  visitors: 10, previousVisitors: 8, signups: 3, previousSignups: 2,
  sources: [
    { source: null, visitors: 6, signups: 1, previousVisitors: 5 },
    { source: "instagram.com", visitors: 4, signups: 2, previousVisitors: 3 },
  ],
  daily: [
    { date: "2026-12-05", visitors: 4, bySource: { "": 3, "instagram.com": 1 } },
    { date: "2026-12-06", visitors: 6, bySource: { "": 2, "instagram.com": 4 } },
  ],
  ...patch,
});

const retention = (patch: Partial<RetentionReport> = {}): RetentionReport => ({
  generatedAt: "2026-12-06T01:00:00Z", asOf: "2026-12-05", dau: 5, wau: 12, mau: 30,
  daily: [{ date: "2026-12-05", members: 5, guests: 15 }, { date: "2026-12-04", members: 5, guests: 5 }],
  cohorts: [{ weekStart: "2026-11-16", size: 10, retained: [6, 4, 3] }],
  ...patch,
});

describe("분석 계산", () => {
  it("비율은 소수 첫째 자리까지 구하고 나눌 값이 없으면 null", () => {
    expect(percent(1, 3)).toBe(33.3);
    expect(percent(2, 3)).toBe(66.7);
    expect(percent(5, 0)).toBeNull();
    expect(formatPercent(null)).toBe("-");
    expect(formatPercent(12.5)).toBe("12.5%");
    expect(stickiness(5, 30)).toBe(16.7);
  });

  it("출처가 없으면 직접 방문으로 부름", () => {
    expect(sourceLabel(null)).toBe("직접 방문 (출처 없음)");
    expect(sourceLabel("google.com")).toBe("google.com");
  });

  it("일별 값은 고른 출처만 뽑고, 그날 없던 출처는 0", () => {
    const { daily } = inflow();
    expect(dailySeries(daily).map((d) => d.count)).toEqual([4, 6]);
    expect(dailySeries(daily, "instagram.com").map((d) => d.count)).toEqual([1, 4]);
    expect(dailySeries(daily, "").map((d) => d.count)).toEqual([3, 2]);
    expect(dailySeries(daily, "naver.com").map((d) => d.count)).toEqual([0, 0]);
  });

  it("회원과 비로그인 방문의 비율", () => {
    expect(visitSplit(retention().daily)).toEqual({ members: 10, guests: 20, memberShare: 33.3 });
    expect(visitSplit([]).memberShare).toBeNull();
  });

  it("가입 주는 월요일 날짜로 표시", () => {
    expect(weekLabel("2026-11-16")).toBe("11월 16일 주");
  });
});

describe("서버 숫자 확인", () => {
  it("맞으면 비어 있음", () => {
    expect(verifyInflow(inflow())).toEqual([]);
    expect(verifyRetention(retention())).toEqual([]);
  });

  it("출처 합, 가입 합, 일별 합이 다르면 알림", () => {
    expect(verifyInflow(inflow({ visitors: 11 }))).toEqual(["출처별 방문자의 합"]);
    expect(verifyInflow(inflow({ signups: 2 }))).toEqual(["출처별 가입의 합"]);
    expect(verifyInflow(inflow({ daily: [{ date: "2026-12-05", visitors: 5, bySource: { "": 3 } }] }))).toEqual(["일별 출처 합이 방문자와 다른 날 1일"]);
  });

  it("활성 회원 순서가 거꾸로이거나 재방문이 가입자보다 많으면 알림", () => {
    expect(verifyRetention(retention({ dau: 20 }))).toEqual(["일간, 주간, 월간 활성 회원의 크기 순서"]);
    expect(verifyRetention(retention({ cohorts: [{ weekStart: "2026-11-16", size: 10, retained: [11] }] }))).toEqual(["가입자보다 재방문이 많은 주 1개"]);
  });
});
