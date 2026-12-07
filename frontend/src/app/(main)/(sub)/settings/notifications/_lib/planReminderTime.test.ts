import { describe, expect, it } from "vitest";
import { hourLabel, PLAN_REMINDER_HOURS, planReminderDescription } from "./planReminderTime";

describe("일정 알림 시각", () => {
  it("6시부터 23시까지 정각을 고른다", () => {
    expect(PLAN_REMINDER_HOURS[0]).toBe(6);
    expect(PLAN_REMINDER_HOURS.at(-1)).toBe(23);
    expect(PLAN_REMINDER_HOURS).toHaveLength(18);
  });

  it("오전 · 오후로 읽는다", () => {
    expect(hourLabel(6)).toBe("오전 6시");
    expect(hourLabel(11)).toBe("오전 11시");
    expect(hourLabel(12)).toBe("오후 12시");
    expect(hourLabel(20)).toBe("오후 8시");
    expect(hourLabel(23)).toBe("오후 11시");
  });

  it("설명 문구에 고른 날과 시각을 넣는다", () => {
    expect(planReminderDescription({ day: "DAY_BEFORE", hour: 20 })).toBe("방문 전날 오후 8시에 계획한 일정을 알려 드려요");
    expect(planReminderDescription({ day: "SAME_DAY", hour: 8 })).toBe("방문 당일 오전 8시에 계획한 일정을 알려 드려요");
  });
});
