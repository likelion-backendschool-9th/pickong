import { describe, expect, it } from "vitest";
import { creatorFeeRate } from "./CreatorGradeSheets";

describe("크리에이터 수수료", () => {
  it("정수 퍼센트를 API 비율로 변환한다", () => {
    expect(creatorFeeRate("0")).toBe(0);
    expect(creatorFeeRate("35")).toBe(0.35);
    expect(creatorFeeRate("100")).toBe(1);
  });

  it("빈 값과 API 제한을 벗어나는 값을 거절한다", () => {
    for (const value of ["", "-1", "101", "2.5", "1e2"]) {
      expect(creatorFeeRate(value)).toBeUndefined();
    }
  });
});
