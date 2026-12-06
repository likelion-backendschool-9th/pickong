import { describe, expect, it } from "vitest";
import { payoutMatches } from "./checkPayout";

describe("지급액 확인", () => {
  it("1원이라도 어긋나면 false", () => {
    const row = { salesAmount: 198000, fee: 39600, withholding: 5220, amount: 153180 };
    expect(payoutMatches(row)).toBe(true);
    expect(payoutMatches({ ...row, amount: 153181 })).toBe(false);
  });
});
