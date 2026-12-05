import { describe, expect, it } from "vitest";
import type { Amounts, SalesReport } from "../_api/salesApi";
import { koreaToday, monthPeriod, periodError, presetPeriod, statementStats, verify, verifyStatement, won } from "./salesReport";

const amounts = (gross: number, refund = 0): Amounts => {
  const fee = gross / 10;
  const refundedFee = refund / 10;
  return {
    salesCount: gross ? 1 : 0, gross, refundCount: refund ? 1 : 0, refund, net: gross - refund,
    fee, refundedFee, netFee: fee - refundedFee, creatorShare: gross - refund - (fee - refundedFee),
  };
};

const report = (): SalesReport => ({
  from: "2026-11-30", to: "2026-12-01", generatedAt: "2026-12-01T00:00:00Z",
  summary: { salesCount: 1, gross: 1000, refundCount: 1, refund: 500, net: 500, fee: 100, refundedFee: 50, netFee: 50, creatorShare: 450 },
  previous: amounts(0),
  daily: [{ date: "2026-11-30", ...amounts(1000) }, { date: "2026-12-01", ...amounts(0, 500) }],
  collections: [], sellers: [], issues: [],
});

describe("매출 계산 확인", () => {
  it("원 단위로 보여 주고 음수는 앞에 부호를 붙인다", () => {
    expect([won(0), won(12000), won(-500)]).toEqual(["0원", "12,000원", "-500원"]);
  });

  it("오늘은 한국 시간으로 정한다", () => {
    expect(koreaToday(new Date("2026-11-30T14:59:59Z"))).toBe("2026-11-30");
    expect(koreaToday(new Date("2026-11-30T15:00:00Z"))).toBe("2026-12-01");
  });

  it("지난달은 첫날부터 말일까지이고 해가 바뀌어도 맞다", () => {
    expect(presetPeriod("lastMonth", "2027-01-15")).toEqual({ from: "2026-12-01", to: "2026-12-31" });
    expect(presetPeriod("thisMonth", "2026-12-04")).toEqual({ from: "2026-12-01", to: "2026-12-04" });
    expect(presetPeriod("last7", "2026-12-04")).toEqual({ from: "2026-11-28", to: "2026-12-04" });
  });

  it("거꾸로 된 기간, 미래, 366일 초과는 받지 않는다", () => {
    expect(periodError({ from: "2026-12-01", to: "2026-12-04" }, "2026-12-04")).toBeNull();
    expect(periodError({ from: "", to: "2026-12-04" }, "2026-12-04")).not.toBeNull();
    expect(periodError({ from: "2026-12-04", to: "2026-12-01" }, "2026-12-04")).not.toBeNull();
    expect(periodError({ from: "2026-12-01", to: "2026-12-05" }, "2026-12-04")).not.toBeNull();
    expect(periodError({ from: "2025-12-04", to: "2026-12-04" }, "2026-12-04")).toBeNull();
    expect(periodError({ from: "2025-12-03", to: "2026-12-04" }, "2026-12-04")).not.toBeNull();
  });

  it("달의 기간은 말일까지이고, 진행 중인 달은 오늘까지다", () => {
    expect(monthPeriod("2028-02", "2028-12-04")).toEqual({ from: "2028-02-01", to: "2028-02-29" });
    expect(monthPeriod("2026-12", "2026-12-04")).toEqual({ from: "2026-12-01", to: "2026-12-04" });
  });

  it("매출표의 월별 합이 연간 합계와 다르면 알려 준다", () => {
    const statement = { year: 2026, generatedAt: "", months: [{ month: "2026-01", closed: true, ...amounts(1000) }], total: amounts(1000) };
    expect(verifyStatement(statement)).toEqual([]);
    expect(verifyStatement({ ...statement, total: amounts(2000) })).toEqual(["월별 합과 연간 합계"]);
  });

  it("합계가 맞으면 비어 있고, 1원이라도 다르면 알려 준다", () => {
    expect(verify(report())).toEqual([]);
    const off = report();
    off.daily[0].gross += 1;
    expect(verify(off)).toHaveLength(2);
    const missing = report();
    missing.daily.pop();
    expect(verify(missing)).toContain("빠진 날짜");
  });
});

describe("월별 회사 매출 통계", () => {
  const month = (m: number, gross: number, closed = true, refund = 0) => ({ month: `2026-${String(m).padStart(2, "0")}`, closed, ...amounts(gross, refund) });

  it("첫 거래 달부터, 마감한 달만으로 평균, 최고, 전월 대비를 낸다", () => {
    const months = [month(1, 0), month(2, 1000), month(3, 3000), month(4, 9000, false)];
    const stats = statementStats({ year: 2026, generatedAt: "", months, total: amounts(13000, 1300) });
    expect([stats.average, stats.closedCount, stats.best?.month, stats.change]).toEqual([200, 2, "2026-03", 2]);
    expect([stats.current?.month, stats.refundRate]).toEqual(["2026-04", 0.1]);
  });

  it("거래가 없거나 전 달이 0이면 비율을 내지 않는다", () => {
    const empty = statementStats({ year: 2026, generatedAt: "", months: [month(1, 0)], total: amounts(0) });
    expect([empty.average, empty.best, empty.change, empty.refundRate]).toEqual([null, null, null, null]);
    const zero = statementStats({ year: 2026, generatedAt: "", months: [month(1, 1000), month(2, 0), month(3, 1000)], total: amounts(2000) });
    expect(zero.change).toBeNull();
  });
});
