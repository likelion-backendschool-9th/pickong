/**
 * 관리자 장소 · 장소 사진 요청 검사 규칙 (백엔드 AdminPlaceCommandService · BusinessHours · 관리자 미디어와 같은 규칙).
 * 서버 쪽 검사라 mock 안에 둡니다. 프론트 입력 화면의 검사는 화면 코드에 따로 있습니다(서버와 화면은 각자 검사).
 */
import type { PlaceCategory } from "../fixtures/types.ts";

/** 장소 종류 (백엔드 장소 카테고리와 같음) */
export const PLACE_CATEGORIES: readonly PlaceCategory[] = [
  "CAFE", "RESTAURANT", "PHOTO_SPOT", "SHOP", "EXHIBITION", "STREET", "PARK", "ATTRACTION", "STATION", "ETC",
];

/** 사진 한 장 최대 크기 (10MB) */
export const ADMIN_PLACE_PHOTO_MAX_BYTES = 10 * 1024 * 1024;
export const ADMIN_PLACE_PHOTO_MIME_TYPES = ["image/jpeg", "image/png", "image/webp"] as const;
export type AdminPlacePhotoMimeType = (typeof ADMIN_PLACE_PHOTO_MIME_TYPES)[number];

/** 사진 id는 Java long 범위의 양수 문자열 */
export const ADMIN_PLACE_MEDIA_ID_MAX = "9223372036854775807";

export function isAdminPlaceMediaId(value: unknown): value is string {
  return typeof value === "string" && /^[1-9][0-9]{0,18}$/.test(value)
    && (value.length < 19 || value <= ADMIN_PLACE_MEDIA_ID_MAX);
}

const UNICODE_TRIM = /^[\u0009-\u000d\u001c-\u0020\u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+|[\u0009-\u000d\u001c-\u0020\u0085\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+$/gu;

/** 양끝의 Unicode 공백을 지움 (공백뿐이면 빈 값) */
export function normalizeAdminPlaceText(value: string): string {
  return value.replace(UNICODE_TRIM, "");
}

/** 자정 기준 분. 1440은 24:00, 그보다 크면 다음날. 한 구간은 최대 24시간 */
const MINUTES_PER_DAY = 1440;

export interface HourInput {
  dayOfWeek: number | null;
  closed: boolean;
  openTime: number | null;
  closeTime: number | null;
}

export interface ExceptionInput {
  exceptionDate: string;
  closed: boolean;
  openTime: number | null;
  closeTime: number | null;
  note: string;
}

function integer(value: number | null): value is number {
  return typeof value === "number" && Number.isInteger(value);
}

function openIntervalMessage(openTime: number | null, closeTime: number | null): string | null {
  if (!integer(openTime) || !integer(closeTime)) return "영업 시작·종료 시간을 입력해 주세요.";
  if (openTime < 0 || openTime >= MINUTES_PER_DAY) return "시작 시간은 해당 요일의 0시부터 24시 전이어야 해요.";
  if (closeTime <= openTime) return "종료 시간은 시작보다 늦어야 해요. 자정을 넘기면 다음날 시각으로 입력해 주세요.";
  if (closeTime > openTime + MINUTES_PER_DAY) return "하루 영업시간은 24시간을 넘길 수 없어요.";
  return null;
}

/** 요일별 영업시간의 첫 번째 오류 문구. 문제가 없으면 null */
export function businessHoursError(rows: readonly HourInput[]): string | null {
  const seen = new Set<number>();
  for (const row of rows) {
    if (!integer(row.dayOfWeek) || row.dayOfWeek < 0 || row.dayOfWeek > 6) return "요일은 일요일(0)부터 토요일(6)까지예요.";
    if (seen.has(row.dayOfWeek)) return "같은 요일을 두 번 등록할 수 없어요.";
    seen.add(row.dayOfWeek);
    if (row.closed) continue;
    const message = openIntervalMessage(row.openTime, row.closeTime);
    if (message) return message;
  }
  return null;
}

const ISO_DATE = /^(\d{4})-(\d{2})-(\d{2})$/;

function isExceptionDate(value: string): boolean {
  const match = ISO_DATE.exec(value);
  if (!match) return false;
  const [year, month, day] = [Number(match[1]), Number(match[2]), Number(match[3])];
  const date = new Date(Date.UTC(year, month - 1, day));
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day;
}

/** 날짜별 예외 영업시간의 첫 번째 오류 문구. 문제가 없으면 null */
export function hoursExceptionsError(rows: readonly ExceptionInput[]): string | null {
  const seen = new Set<string>();
  for (const row of rows) {
    if (!isExceptionDate(row.exceptionDate)) return "날짜를 확인해 주세요.";
    if (seen.has(row.exceptionDate)) return "같은 날짜를 두 번 등록할 수 없어요.";
    seen.add(row.exceptionDate);
    if (row.closed) {
      if (row.openTime != null || row.closeTime != null) return "휴무일에는 영업시간을 넣지 않아 주세요.";
      continue;
    }
    const message = openIntervalMessage(row.openTime, row.closeTime);
    if (message) return message;
  }
  return null;
}
