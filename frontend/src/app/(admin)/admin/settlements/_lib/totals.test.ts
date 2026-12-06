import { describe, expect, it } from "vitest";
import { monthOf, totalsOf } from "./totals";

describe("정산 합계", () => {
  it("월은 한국 시각 기준", () => {
    expect(monthOf("2026-11-30T15:00:00Z")).toBe("2026-12");
    expect(monthOf("2026-11-30T14:59:59Z")).toBe("2026-11");
  });

  it("몫, 원천징수, 지급액을 더한다", () => {
    const row = { salesAmount: 1000, fee: 300, withholding: 20, amount: 680 };
    expect(totalsOf([row, row])).toEqual({ salesAmount: 2000, fee: 600, share: 1400, withholding: 40, amount: 1360 });
    expect(totalsOf([]).amount).toBe(0);
  });
});
