import { describe, expect, it } from "vitest";
import { isClosedMonth, latestClosedMonth } from "./CloseSettlementSheet";

describe("수동 정산의 대상 월", () => {
  it("한국 시간 월 경계부터 바로 전 달을 선택할 수 있다", () => {
    expect(latestClosedMonth(new Date("2026-12-31T14:59:59Z"))).toBe("2026-11");
    expect(latestClosedMonth(new Date("2026-12-31T15:00:00Z"))).toBe("2026-12");
  });

  it("열린 월과 잘못된 형식을 거부한다", () => {
    expect(isClosedMonth("2026-12", "2026-12")).toBe(true);
    for (const invalid of ["2027-01", "2026-13", "0000-01", "2026-1", ""]) {
      expect(isClosedMonth(invalid, "2026-12")).toBe(false);
    }
  });
});
