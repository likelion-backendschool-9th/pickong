import { describe, expect, it } from "vitest";
import { ledgerTypeFrom, periodFrom, salesHref, yearFrom } from "./salesUrl";

const params = (query: string) => new URLSearchParams(query);
const TODAY = "2026-12-06";

describe("매출 화면 주소", () => {
  it("기간이 없거나 날짜가 아니면 이번 달", () => {
    expect(periodFrom(params(""), TODAY)).toEqual({ from: "2026-12-01", to: TODAY });
    expect(periodFrom(params("from=abc&to=2026-02-30"), TODAY)).toEqual({ from: "2026-12-01", to: TODAY });
    expect(periodFrom(null, TODAY)).toEqual({ from: "2026-12-01", to: TODAY });
  });

  it("주소의 기간을 읽고, 지운 입력칸은 빈 값으로 둠", () => {
    expect(periodFrom(params("from=2026-11-01&to=2026-11-30"), TODAY)).toEqual({ from: "2026-11-01", to: "2026-11-30" });
    expect(periodFrom(params("from=&to=2026-11-30"), TODAY)).toEqual({ from: "", to: "2026-11-30" });
  });

  it("거래 종류와 연도는 정해진 값만 받음", () => {
    expect(ledgerTypeFrom(params("type=REFUND"))).toBe("REFUND");
    expect(ledgerTypeFrom(params("type=other"))).toBe("");
    expect(yearFrom(params("year=2026"), 2026, 2027)).toBe(2026);
    expect(yearFrom(params("year=2025"), 2026, 2027)).toBe(2027);
    expect(yearFrom(params("year=2028"), 2026, 2027)).toBe(2027);
    expect(yearFrom(params("year=abc"), 2026, 2027)).toBe(2027);
  });

  it("보기를 바꿔도 기간이 남고, 빈 view와 type은 빠짐", () => {
    const current = params("view=ledger&from=2026-11-01&to=2026-11-30&type=SALE");
    expect(salesHref(current, { view: "daily" })).toBe("/admin/sales?view=daily&from=2026-11-01&to=2026-11-30&type=SALE");
    expect(salesHref(current, { view: "", type: "" })).toBe("/admin/sales?from=2026-11-01&to=2026-11-30");
    expect(salesHref(params(""), { view: "" })).toBe("/admin/sales");
    expect(salesHref(params(""), { from: "" })).toBe("/admin/sales?from=");
  });
});
