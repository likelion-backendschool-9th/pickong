import { blocksPurchaseAccess, processingStatusOf } from "./refundRules.ts";
import { db, findUser, ME_ID } from "../db.ts";
import { HttpError } from "../router.ts";
import { CREATOR_FEE_RATE } from "../feeRate.ts";

/**
 * 월 정산 mock (#445). 판매마다 어느 정산에 들어갔는지 남겨 같은 판매가 두 번 지급되지 않게 함
 */
const DAY = 86_400_000;

/** 임시 기준: 팀에서 정하지 않은 값. 크리에이터 몫(원천징수 전) 기준 */
export const MIN_PAYOUT = 100_000;
/** 임시 기준: 환불 가능 기간이 지난 판매만 정산. 실제 판정은 백엔드 RefundWindowPolicy */
export const HOLD_DAYS = 7;

export interface LedgerSale { id: string; userId: string; collectionId: string; collectionTitle: string; buyerUsername: string; soldAt: string; amount: number; fee: number; refunded: boolean; refundPending?: boolean }

export interface SettlementEvent { at: string; actor: string; action: "CLOSE" | "HOLD" | "RELEASE" | "PAID"; note: string | null }

export interface SettlementRow {
  holdReason: string | null; events: SettlementEvent[]; closedPeriod?: string;
  id: string; userId: string; saleIds: string[]; requestedAt: string; periodFrom: string; periodTo: string;
  salesCount: number; salesAmount: number; fee: number; preTaxAmount: number;
  status: "PENDING" | "HELD" | "CONFIRMED" | "PAID"; paidAt: string | null;
}

const ago = (days: number) => new Date(Date.now() - days * DAY).toISOString();

const seed = (userId: string, prefix: string, count: number, daysAgo: number): LedgerSale[] =>
  Array.from({ length: count }, (_, i) => ({
    id: `${prefix}-${i}`, userId, collectionId: "mock-" + prefix, collectionTitle: "성수 카페 지도", buyerUsername: `buyer${i + 1}`,
    soldAt: ago(daysAgo + (i % 5)), amount: 9900, fee: Math.round(9900 * CREATOR_FEE_RATE), refunded: false,
  }));

const seeded: LedgerSale[] = [
  ...seed("u-jimin", "j1", 20, 70), ...seed("u-jimin", "j2", 30, 40), ...seed("u-jimin", "j3", 5, 20),
  ...seed("u-walker", "w1", 15, 30), ...seed(ME_ID, "me1", 20, 30), ...seed(ME_ID, "me2", 3, 1),
];

export function salesOf(userId: string, feeRate = CREATOR_FEE_RATE): LedgerSale[] {
  const mine = new Map(db.collections.filter((c) => c.ownerId === userId).map((c) => [c.id, c.title]));
  const bought = db.purchases.filter((p) => mine.has(p.collectionId)).map((p) => ({
    id: p.id, userId, collectionId: p.collectionId, collectionTitle: mine.get(p.collectionId)!, buyerUsername: findUser(p.userId)?.username ?? "알 수 없음",
    soldAt: p.purchasedAt, amount: p.amount, fee: p.fee ?? Math.round(p.amount * feeRate), refunded: p.status === "REFUNDED" || processingStatusOf(p) === "COMPLETED", refundPending: blocksPurchaseAccess(p),
  }));
  return [...seeded.filter((s) => s.userId === userId), ...bought].sort((a, b) => b.soldAt.localeCompare(a.soldAt) || b.id.localeCompare(a.id));
}

function totals(sales: LedgerSale[]) {
  const salesAmount = sales.reduce((n, s) => n + s.amount, 0);
  const fee = sales.reduce((n, s) => n + s.fee, 0);
  const share = salesAmount - fee;
  return { salesCount: sales.length, salesAmount, fee, share };
}

function row(id: string, userId: string, sales: LedgerSale[], requestedAt: string, status: SettlementRow["status"], paidAt: string | null = null): SettlementRow {
  const { salesCount, salesAmount, fee, share } = totals(sales);
  const dates = sales.map((s) => s.soldAt).sort();
  return {
    id, userId, saleIds: sales.map((s) => s.id), requestedAt, periodFrom: dates[0], periodTo: dates[dates.length - 1],
    salesCount, salesAmount, fee, preTaxAmount: share, status, paidAt, holdReason: null,
    events: [
      { at: requestedAt, actor: "system", action: "CLOSE", note: null },
      ...(paidAt ? [{ at: paidAt, actor: "mock-super-admin", action: "PAID" as const, note: null }] : []),
    ],
  };
}

const bySeed = (prefix: string) => seeded.filter((s) => s.id.startsWith(`${prefix}-`));

export const settlementRows: SettlementRow[] = [
  row("st-1", "u-jimin", bySeed("j1"), ago(60), "PAID", ago(58)),
  row("st-2", "u-jimin", bySeed("j2"), ago(3), "PENDING"),
  row("st-3", "u-walker", bySeed("w1"), ago(3), "PENDING"),
];

const linkedIds = () => new Set(settlementRows.flatMap((r) => r.saleIds));

function openSales(userId: string, now: number) {
  const linked = linkedIds();
  // 환불 대기 판매는 누적 대기에만 포함한다.
  const open = salesOf(userId).filter((s) => !s.refunded && !linked.has(s.id));
  const ready = (s: LedgerSale) => !s.refundPending && Date.parse(s.soldAt) <= now - HOLD_DAYS * DAY;
  return { ready: open.filter(ready), waiting: open.filter((s) => !ready(s)) };
}

/** 다음 월 정산에 들어갈 금액. 최소 금액이 안 되면 다음 달로 넘어감 */
export function accrual(userId: string, now = Date.now()) {
  const { ready, waiting } = openSales(userId, now);
  const { share, salesCount, salesAmount, fee } = totals(ready);
  return {
    minAmount: MIN_PAYOUT, holdDays: HOLD_DAYS, salesCount, salesAmount, fee, share,
    pendingShare: totals(waiting).share, eligible: share >= MIN_PAYOUT,
  };
}

/** 판매가 있었던 크리에이터 */
export const creatorIds = () => [...new Set([...seeded.map((s) => s.userId), ...db.purchases.flatMap((p) => db.collections.find((c) => c.id === p.collectionId)?.ownerId ?? [])])];

/** 월 마감. 최소 금액을 넘긴 크리에이터만 정산을 만들고, 나머지는 그대로 이월 */
export function closeMonth(userIds: string[], now = Date.now()) {
  const created = userIds.filter((userId) => accrual(userId, now).eligible).map((userId, i) =>
    row(`st-${settlementRows.length + 1 + i}`, userId, openSales(userId, now).ready, new Date(now).toISOString(), "PENDING"));
  settlementRows.push(...created);
  return created;
}

export function closeSellerMonth(userId: string, period: string, actor: string, now = Date.now()) {
  if (!/^(?!0000)\d{4}-(0[1-9]|1[0-2])$/.test(period)) {
    throw new HttpError(400, "INVALID_INPUT", "정산 대상 월을 확인해 주세요.");
  }
  const [year, month] = period.split("-").map(Number);
  const cutoff = new Date(period + "-01T00:00:00+09:00");
  // UTC로 다음 달의 첫 자정을 만든 뒤 한국 시간의 자정으로 맞춘다.
  cutoff.setUTCFullYear(year, month, 1);
  cutoff.setUTCHours(-9, 0, 0, 0);
  if (now < cutoff.getTime()) throw new HttpError(409, "SETTLEMENT_PERIOD_OPEN", "아직 마감할 수 없는 정산 대상 월이에요.");
  const mine = settlementRows.filter((item) => item.userId === userId);
  const periodOf = (item: SettlementRow) => item.closedPeriod ?? item.periodTo.slice(0, 7);
  const existing = mine.find((item) => periodOf(item) === period);
  if (existing) return existing;
  if (mine.some((item) => periodOf(item) > period)) {
    throw new HttpError(409, "SETTLEMENT_PERIOD_OUT_OF_ORDER", "이 판매자의 더 최근 정산이 이미 마감됐어요.");
  }
  const ready = openSales(userId, cutoff.getTime()).ready;
  if (totals(ready).share < MIN_PAYOUT) return undefined;
  const created = row("st-" + (settlementRows.length + 1), userId, ready, new Date(now).toISOString(), "PENDING");
  created.closedPeriod = period;
  created.events[0] = { at: created.requestedAt, actor, action: "CLOSE", note: period };
  settlementRows.push(created);
  return created;
}

const find = (id: string) => {
  const found = settlementRows.find((r) => r.id === id);
  if (!found) throw new HttpError(404, "NOT_FOUND", "정산을 찾을 수 없어요.");
  return found;
};

export const record = (r: SettlementRow, actor: string, action: SettlementEvent["action"], note: string | null = null) =>
  r.events.push({ at: new Date().toISOString(), actor, action, note });

export const settlementById = (id: string) => find(id);

export function processSettlement(id: string, action: string, actor = "mock", reason = "") {
  const found = find(id);
  if (action !== "HOLD" && action !== "RELEASE") {
    throw new HttpError(400, "INVALID_INPUT", "처리 방법을 확인해 주세요.");
  }
  if (action === "HOLD" ? found.status !== "PENDING" : found.status !== "HELD") {
    throw new HttpError(409, "SETTLEMENT_STATE_CONFLICT", "이미 상태가 바뀐 정산이에요.");
  }
  const why = reason.trim();
  const length = [...why].length;
  if (action === "HOLD" && (length < 2 || length > 200)) throw new HttpError(400, "INVALID_INPUT", "보류 사유를 2자 이상 200자 이하로 적어 주세요.");
  found.status = action === "HOLD" ? "HELD" : "PENDING";
  found.holdReason = action === "HOLD" ? why : null;
  record(found, actor, action, found.holdReason);
  return found;
}

export function publicRow(r: SettlementRow) {
  const { id, requestedAt, periodFrom, periodTo, salesCount, salesAmount, fee, preTaxAmount, status, paidAt } = r;
  return { id, requestedAt, periodFrom: periodFrom.slice(0, 10), periodTo: periodTo.slice(0, 10), salesCount, salesAmount, fee, preTaxAmount, status, paidAt };
}

export function saleDto(sale: LedgerSale) {
  const row = settlementRows.find((r) => r.saleIds.includes(sale.id));
  const { id, collectionId, collectionTitle, soldAt, amount, fee, refunded } = sale;
  return {
    id, collectionId, collectionTitle, soldAt, amount, fee, refunded, net: amount - fee,
    refundStatus: refunded ? "COMPLETED" : sale.refundPending ? "REQUESTED" : null,
    settlementId: row?.id ?? null, settlementStatus: row?.status ?? null,
  };
}

export function settlementPage<T>(rows: T[], page: string | null) {
  const number = Number(page);
  if (!Number.isInteger(number) || number < 0 || number > 10_000) {
    throw new HttpError(400, "INVALID_INPUT", "페이지를 확인해 주세요.");
  }
  const start = number * 25;
  return { items: rows.slice(start, start + 25), hasNext: rows.length > start + 25 };
}
