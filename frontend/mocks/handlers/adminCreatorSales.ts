/**
 * 크리에이터별 판매 집계 mock (#445). 정산 신청과 같은 판매 목록에서 셈
 */
import type { LedgerSale } from "./settlementLedger.ts";

const DAY = 86_400_000;

const iso = (at: number) => new Date(at).toISOString().slice(0, 10);

function bucket(date: string, unit: string) {
  const at = Date.parse(date);
  if (unit === "DAY") return { from: date, to: date };
  if (unit === "WEEK") {
    const monday = at - ((new Date(at).getUTCDay() + 6) % 7) * DAY;
    return { from: iso(monday), to: iso(monday + 6 * DAY) };
  }
  const [year, month] = date.split("-").map(Number);
  return { from: `${date.slice(0, 7)}-01`, to: iso(Date.UTC(year, month, 0)) };
}

function amounts(sales: LedgerSale[]) {
  const sum = (list: LedgerSale[], key: "amount" | "fee") => list.reduce((n, x) => n + x[key], 0);
  const refunds = sales.filter((x) => x.refunded);
  const [gross, fee, refund, refundedFee] = [sum(sales, "amount"), sum(sales, "fee"), sum(refunds, "amount"), sum(refunds, "fee")];
  return {
    salesCount: sales.length, gross, refundCount: refunds.length, refund, net: gross - refund,
    fee, refundedFee, netFee: fee - refundedFee, creatorShare: gross - refund - (fee - refundedFee),
  };
}

export function creatorSales(sales: LedgerSale[], unit: string) {
  const groups = new Map<string, { from: string; to: string; list: LedgerSale[] }>();
  for (const sale of sales) {
    const range = bucket(iso(Date.parse(sale.soldAt) + 9 * 3_600_000), unit);
    const group = groups.get(range.from) ?? { ...range, list: [] };
    group.list.push(sale);
    groups.set(range.from, group);
  }
  const rows = [...groups.values()].sort((a, b) => b.from.localeCompare(a.from)).slice(0, 100)
    .map(({ from, to, list }) => ({ from, to, ...amounts(list) }));
  return { rows, total: amounts(sales) };
}
