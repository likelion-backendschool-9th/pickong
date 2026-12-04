import { describe, expect, it } from "vitest";
import { csv, csvText, groups, ledger, monthly, report } from "./adminSales.ts";

const now = Date.parse("2026-12-04T03:00:00Z");
const query = new URLSearchParams({ from: "2026-10-01", to: "2026-12-04" });

describe("매출 mock", () => {
  it("원장의 합이 기간 합계와 1원까지 같다", () => {
    const { summary, daily } = report(query, now);
    const rows = ledger(query, now);
    expect(summary.refundCount).toBeGreaterThan(0);
    expect(rows.reduce((t, r) => t + r.amount, 0)).toBe(summary.net);
    expect(rows.reduce((t, r) => t + r.fee, 0)).toBe(summary.netFee);
    expect(rows.reduce((t, r) => t + r.creatorShare, 0)).toBe(summary.creatorShare);
    expect(daily.reduce((t, d) => t + d.gross, 0)).toBe(summary.gross);
    expect(csv(query, now).trim().split("\r\n")).toHaveLength(rows.length + 1);
  });

  it("컬렉션별, 크리에이터별 전체의 합이 기간 합계와 같다", () => {
    const { summary } = report(query, now);
    for (const kind of ["collections", "sellers"] as const) {
      const page = groups(kind, query, now);
      expect(page.totals).toEqual(summary);
      expect(page.hasNext).toBe(false);
      expect((page.items as { net: number }[]).reduce((t, i) => t + i.net, 0)).toBe(summary.net);
    }
  });

  it("월별 매출표는 이번 달까지이고, 각 달이 그 달의 기간 합계와 같다", () => {
    const statement = monthly(new URLSearchParams({ year: "2026" }), now);
    expect(statement.months).toHaveLength(12);
    expect(statement.months.filter((m) => !m.closed).map((m) => m.month)).toEqual(["2026-12"]);
    const { summary } = report(new URLSearchParams({ from: "2026-11-01", to: "2026-11-30" }), now);
    expect(statement.months[10]).toMatchObject(summary);
    expect(statement.months.reduce((t, m) => t + m.netFee, 0)).toBe(statement.total.netFee);
    expect(() => monthly(new URLSearchParams({ year: "2027" }), now)).toThrow();
  });

  it("같은 날에는 언제 불러와도 같은 금액이다", () => {
    const early = Date.parse("2026-12-03T15:01:00Z");
    const late = Date.parse("2026-12-04T14:59:00Z");
    expect(monthly(new URLSearchParams({ year: "2026" }), early).months).toEqual(monthly(new URLSearchParams({ year: "2026" }), late).months);
  });

  it("수식으로 읽히는 글자는 앞에 따옴표를 붙인다", () => {
    expect(csvText("=1+1")).toBe(`"'=1+1"`);
    expect(csvText('가,"나"')).toBe('"가,""나"""');
  });

  it("거꾸로 된 기간과 모르는 거래 종류는 거절한다", () => {
    expect(() => ledger(new URLSearchParams({ from: "2026-12-01", to: "2026-12-04", type: "ALL" }), now)).toThrow();
    expect(() => report(new URLSearchParams({ from: "2026-12-04", to: "2026-12-01" }), now)).toThrow();
  });
});
