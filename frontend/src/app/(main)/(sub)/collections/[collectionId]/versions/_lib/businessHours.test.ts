import { describe, expect, it } from "vitest";
import { formatVersionHours } from "./businessHours";

describe("formatVersionHours", () => {
  it("요일과 시작–종료를 보여 줍니다", () => {
    expect(formatVersionHours({ dayOfWeek: 1, openTime: 600, closeTime: 1320, closed: false })).toBe("월 10:00–22:00");
  });

  it("휴무 · 24시간 · 자정을 넘기는 종료", () => {
    expect(formatVersionHours({ dayOfWeek: 0, openTime: 0, closeTime: 0, closed: true })).toBe("일 휴무");
    expect(formatVersionHours({ dayOfWeek: 6, openTime: 0, closeTime: 1440, closed: false })).toBe("토 24시간");
    expect(formatVersionHours({ dayOfWeek: 5, openTime: 660, closeTime: 1500, closed: false })).toBe("금 11:00–익일 01:00");
    expect(formatVersionHours({ dayOfWeek: 2, openTime: 1080, closeTime: 1440, closed: false })).toBe("화 18:00–24:00");
  });
});
