import { routes } from "@/shared/config/routes";
import type { Period } from "../_api/salesApi";
import { presetPeriod } from "./salesReport";

/** 매출 화면의 보기와 필터는 주소에 담아 새로고침과 링크 공유에도 남게 함 */
type Params = { get(name: string): string | null; toString(): string } | null;

const isDate = (value: string) => /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value)) && new Date(value).toISOString().startsWith(value);

/** 없거나 날짜가 아니면 이번 달. 빈 값은 입력칸을 지운 상태라 그대로 둠 */
export function periodFrom(params: Params, today: string): Period {
  const fallback = presetPeriod("thisMonth", today);
  const read = (name: "from" | "to") => {
    const value = params?.get(name);
    return value === "" || (value && isDate(value)) ? value : fallback[name];
  };
  return { from: read("from"), to: read("to") };
}

export function ledgerTypeFrom(params: Params): "" | "SALE" | "REFUND" {
  const type = params?.get("type");
  return type === "SALE" || type === "REFUND" ? type : "";
}

export function yearFrom(params: Params, first: number, thisYear: number): number {
  const year = Number(params?.get("year"));
  return Number.isInteger(year) && year >= first && year <= thisYear ? year : thisYear;
}

/** 지금 주소의 값을 유지한 채 바꿀 것만 덮어씀. 빈 view와 type은 주소에서 뺌 */
export function salesHref(params: Params, patch: Partial<Record<"view" | "type" | "year" | "from" | "to", string>>): string {
  const next = new URLSearchParams(params?.toString());
  for (const [name, value] of Object.entries(patch)) {
    if (value === "" && name !== "from" && name !== "to") next.delete(name);
    else next.set(name, value);
  }
  const query = next.toString();
  return query ? `${routes.adminSales()}?${query}` : routes.adminSales();
}
