/** 화면 상태를 주소에서 읽는 순수 함수. 잘못된 값은 기본값으로 처리해 주소를 손으로 고쳐도 화면이 깨지지 않음 */

/** 허용한 값 중 하나. 아니면 기본값 */
export function oneOf<T extends string>(value: string | null, allowed: readonly T[], fallback: T): T {
  return allowed.find((item) => item === value) ?? fallback;
}

/** 허용한 숫자 중 하나. 아니면 기본값 */
export function numberOf(value: string | null, allowed: readonly number[], fallback: number): number {
  const parsed = value !== null && /^\d+$/.test(value) ? Number(value) : NaN;
  return allowed.includes(parsed) ? parsed : fallback;
}

/** 주소의 쪽 번호(1부터)를 화면의 쪽 번호(0부터)로. 잘못된 값은 첫 쪽 */
export function pageOf(value: string | null): number {
  const parsed = value !== null && /^[1-9]\d{0,5}$/.test(value) ? Number(value) : 1;
  return parsed - 1;
}

/** 화면의 쪽 번호(0부터)를 주소의 값(1부터)으로 */
export const pageParam = (page: number) => String(page + 1);

export type SearchChange = { name: string; value: string; defaultValue?: string };

/** 여러 칸을 한 주소에 반영. 기본값이면 그 칸을 뺌. 먼저 넣은 값은 뒤에 넣은 값이 덮지 않는 한 남음 */
export function applySearchChanges(search: string, changes: readonly SearchChange[]): string {
  const params = new URLSearchParams(search);
  for (const { name, value, defaultValue = "" } of changes) {
    if (value === defaultValue) params.delete(name);
    else params.set(name, value);
  }
  return params.toString();
}

/** 2026-02-28 처럼 실제 있는 날짜만. 아니면 빈 문자열 */
export function dateOf(value: string | null): string {
  if (value === null || !/^\d{4}-\d{2}-\d{2}$/.test(value)) return "";
  const date = new Date(`${value}T00:00:00Z`);
  return !Number.isNaN(date.getTime()) && date.toISOString().startsWith(value) ? value : "";
}

/** 2026-12 처럼 실제 있는 달만. 아니면 빈 문자열 */
export function monthParam(value: string | null): string {
  return value !== null && /^\d{4}-(0[1-9]|1[0-2])$/.test(value) ? value : "";
}
