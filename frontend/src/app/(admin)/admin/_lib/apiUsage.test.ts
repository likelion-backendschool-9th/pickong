import { describe, expect, it } from "vitest";
import { apisOverThreshold, limitState, parseLimit } from "./apiUsage";

describe("API 한도", () => {
  it("80%와 100%에서 단계가 바뀌고, 한도가 없으면 판단하지 않는다", () => {
    expect([limitState(799, 1000)?.level, limitState(800, 1000)?.level, limitState(1000, 1000)?.level]).toEqual(["ok", "warn", "over"]);
    expect(limitState(5, null)).toBeNull();
  });
});

describe("API 한도 입력", () => {
  it("비우면 한도 없음, 0과 음수, 소수, 글자, 너무 큰 값은 거절", () => {
    expect([parseLimit(" "), parseLimit("1,000"), parseLimit("1"), parseLimit("10000000")]).toEqual([null, 1000, 1, 10_000_000]);
    for (const bad of ["0", "-1", "1.5", "abc", "1e3", "10000001"]) expect(parseLimit(bad), bad).toBeUndefined();
  });

  it("80% 이상인 API만 알림 대상", () => {
    const apis = [{ month: 80, monthlyLimit: 100 }, { month: 79, monthlyLimit: 100 }, { month: 999, monthlyLimit: null }];
    expect(apisOverThreshold(apis)).toEqual([apis[0]]);
  });
});
