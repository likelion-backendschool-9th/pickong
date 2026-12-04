import { describe, expect, it } from "vitest";
import { csv, csvText, groups, ledger, report } from "./adminSales.ts";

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

  it("수식으로 읽히는 글자는 앞에 따옴표를 붙인다", () => {
    expect(csvText("=1+1")).toBe(`"'=1+1"`);
    expect(csvText('가,"나"')).toBe('"가,""나"""');
  });

  it("거꾸로 된 기간은 거절한다", () => {
    expect(() => report(new URLSearchParams({ from: "2026-12-04", to: "2026-12-01" }), now)).toThrow();
  });
});
