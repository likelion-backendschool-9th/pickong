/** 통계 차트의 계산. 서버 숫자를 그리기 좋게 묶고 채울 뿐 새 숫자를 만들지 않음 */

export interface Slice {
  label: string;
  value: number;
  /** 많은 항목을 묶은 기타 칸. 차트에서 회색으로 그림 */
  other?: boolean;
}

/** 소수 첫째 자리까지의 백분율. 나눌 값이 없으면 null */
export const percentOf = (part: number, whole: number) => (whole > 0 ? Math.round((part / whole) * 1000) / 10 : null);

/**
 * 큰 순으로 max개만 색을 주고 나머지는 합쳐 기타 하나로(회색). 0인 항목은 뺌.
 * 나머지가 하나뿐이면 이름은 그대로 두고 회색 칸으로만 구분함. 구분 색이 모자라 색을 되풀이하지 않기 위함
 */
export function foldSlices(slices: Slice[], max = 5): Slice[] {
  const sorted = slices.filter((s) => s.value > 0).sort((a, b) => b.value - a.value);
  if (sorted.length <= max) return sorted;
  const rest = sorted.slice(max);
  const folded: Slice = rest.length === 1 ? { ...rest[0], other: true } : { label: "기타", value: rest.reduce((sum, s) => sum + s.value, 0), other: true };
  return [...sorted.slice(0, max), folded];
}

/** 월별 값을 오래된 달부터 늘어놓고, 비어 있는 달은 0으로 채움 */
export function fillMonths(months: { month: string; count: number }[]): { month: string; count: number }[] {
  if (months.length === 0) return [];
  const byMonth = new Map(months.map((m) => [m.month, m.count]));
  const keys = [...byMonth.keys()].sort();
  const [fromYear, fromMonth] = keys[0].split("-").map(Number);
  const [toYear, toMonth] = keys[keys.length - 1].split("-").map(Number);
  const filled: { month: string; count: number }[] = [];
  for (let year = fromYear, month = fromMonth; year < toYear || (year === toYear && month <= toMonth); month === 12 ? (year++, (month = 1)) : month++) {
    const key = `${year}-${String(month).padStart(2, "0")}`;
    filled.push({ month: key, count: byMonth.get(key) ?? 0 });
  }
  return filled;
}

/** 2026-12 를 12월로. 해가 바뀌는 첫 달(1월)에는 해도 붙임 */
export function monthLabel(month: string, index = 1) {
  const [year, number] = month.split("-");
  return Number(number) === 1 && index > 0 ? `${year}년 1월` : `${Number(number)}월`;
}

/** 눈금이 깔끔한 숫자가 되도록 최댓값을 올림 */
export function niceMax(value: number) {
  const unit = 10 ** Math.floor(Math.log10(Math.max(value, 4)));
  return Math.ceil(Math.max(value, 4) / unit) * unit;
}
