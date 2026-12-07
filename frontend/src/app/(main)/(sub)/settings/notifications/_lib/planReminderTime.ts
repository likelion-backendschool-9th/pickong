import type { PlanReminderTime } from "../../_api/accountApi";

/** 고를 수 있는 정각 (한국 시간, 백엔드 PlanReminderTime 6~23과 같음) */
export const PLAN_REMINDER_HOURS = Array.from({ length: 18 }, (_, i) => i + 6);

export const PLAN_REMINDER_DAYS: { value: PlanReminderTime["day"]; label: string }[] = [
  { value: "DAY_BEFORE", label: "전날" },
  { value: "SAME_DAY", label: "당일" },
];

/** 20 → "오후 8시", 12 → "오후 12시", 6 → "오전 6시" */
export function hourLabel(hour: number): string {
  if (hour < 12) return `오전 ${hour}시`;
  return `오후 ${hour === 12 ? 12 : hour - 12}시`;
}

/** 설명 문구: "방문 전날 오후 8시에 계획한 일정을 알려 드려요" */
export function planReminderDescription(time: PlanReminderTime): string {
  const day = time.day === "DAY_BEFORE" ? "방문 전날" : "방문 당일";
  return `${day} ${hourLabel(time.hour)}에 계획한 일정을 알려 드려요`;
}
