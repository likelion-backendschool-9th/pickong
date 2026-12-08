import { toHHmm } from "@/shared/lib/time";

/** 판매 버전 장소의 영업시간 표시 (요일 0=일 ~ 6=토, 시각은 자정부터의 분). React를 쓰지 않는 순수 함수입니다. */

const MINUTES_PER_DAY = 1440;
const DAY_LABELS = ["일", "월", "화", "수", "목", "금", "토"] as const;

interface Hours {
  dayOfWeek: number;
  openTime: number;
  closeTime: number;
  closed: boolean;
}

/** 1440은 24:00, 그보다 크면 "익일 02:00"처럼 다음 날 */
function clock(minutes: number) {
  if (minutes === MINUTES_PER_DAY) return "24:00";
  if (minutes > MINUTES_PER_DAY) return `익일 ${toHHmm(minutes - MINUTES_PER_DAY)}`;
  return toHHmm(minutes);
}

/** 한 요일 → "월 10:00–22:00" · "일 휴무" · "토 24시간" */
export function formatVersionHours(hours: Hours): string {
  const day = DAY_LABELS[hours.dayOfWeek] ?? "?";
  if (hours.closed) return `${day} 휴무`;
  if (hours.openTime === 0 && hours.closeTime === MINUTES_PER_DAY) return `${day} 24시간`;
  return `${day} ${clock(hours.openTime)}–${clock(hours.closeTime)}`;
}
