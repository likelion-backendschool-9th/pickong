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

export interface LedgerSale { id: string; userId: string; collectionTitle: string; buyerUsername: string; soldAt: string; amount: number; fee: number; refunded: boolean; refundPending?: boolean }

export interface SettlementEvent { at: string; actor: string; action: "CLOSE" | "HOLD" | "RELEASE" | "FILE_CREATED" | "FILE_DOWNLOADED" | "CANCEL_TRANSFER" | "PAID"; note: string | null }

export interface SettlementRow {
  holdReason: string | null; events: SettlementEvent[];
  id: string; userId: string; saleIds: string[]; requestedAt: string; periodFrom: string; periodTo: string;
  salesCount: number; salesAmount: number; fee: number; withholding: number; amount: number;
  status: "SCHEDULED" | "HELD" | "TRANSFERRING" | "PAID"; paidAt: string | null; batchId: string | null;
}

const ago = (days: number) => new Date(Date.now() - days * DAY).toISOString();

/** 개인 크리에이터 원천징수: 소득세 3%와 지방소득세(소득세의 10%), 각각 10원 미만 버림 */
export function withholdingOf(share: number) {
  const income = Math.floor((share * 3) / 1000) * 10;
  return income + Math.floor(income / 100) * 10;
}

const seed = (userId: string, prefix: string, count: number, daysAgo: number): LedgerSale[] =>
  Array.from({ length: count }, (_, i) => ({
    id: `${prefix}-${i}`, userId, collectionTitle: "성수 카페 지도", buyerUsername: `buyer${i + 1}`,
    soldAt: ago(daysAgo + (i % 5)), amount: 9900, fee: Math.round(9900 * CREATOR_FEE_RATE), refunded: false,
  }));

const seeded: LedgerSale[] = [
  ...seed("u-jimin", "j1", 20, 70), ...seed("u-jimin", "j2", 30, 40), ...seed("u-jimin", "j3", 5, 20),
  ...seed("u-walker", "w1", 15, 30), ...seed(ME_ID, "me1", 20, 30), ...seed(ME_ID, "me2", 3, 1),
];

export function salesOf(userId: string, feeRate = CREATOR_FEE_RATE): LedgerSale[] {
  const mine = new Map(db.collections.filter((c) => c.ownerId === userId).map((c) => [c.id, c.title]));
  const bought = db.purchases.filter((p) => mine.has(p.collectionId)).map((p) => ({
    id: p.id, userId, collectionTitle: mine.get(p.collectionId)!, buyerUsername: findUser(p.userId)?.username ?? "알 수 없음",
    soldAt: p.purchasedAt, amount: p.amount, fee: p.fee ?? Math.round(p.amount * feeRate), refunded: p.status === "REFUNDED" || processingStatusOf(p) === "COMPLETED", refundPending: blocksPurchaseAccess(p),
  }));
  return [...seeded.filter((s) => s.userId === userId), ...bought].sort((a, b) => b.soldAt.localeCompare(a.soldAt));
}

function totals(sales: LedgerSale[]) {
  const salesAmount = sales.reduce((n, s) => n + s.amount, 0);
  const fee = sales.reduce((n, s) => n + s.fee, 0);
  const share = salesAmount - fee;
  const withholding = withholdingOf(share);
  return { salesCount: sales.length, salesAmount, fee, share, withholding, amount: share - withholding };
}

function row(id: string, userId: string, sales: LedgerSale[], requestedAt: string, status: SettlementRow["status"], paidAt: string | null = null): SettlementRow {
  const { salesCount, salesAmount, fee, withholding, amount } = totals(sales);
  const dates = sales.map((s) => s.soldAt).sort();
  return {
    id, userId, saleIds: sales.map((s) => s.id), requestedAt, periodFrom: dates[0], periodTo: dates[dates.length - 1],
    salesCount, salesAmount, fee, withholding, amount, status, paidAt, batchId: null, holdReason: null,
    events: [
      { at: requestedAt, actor: "system", action: "CLOSE", note: null },
      ...(paidAt ? [{ at: paidAt, actor: "mock-super-admin", action: "PAID" as const, note: null }] : []),
    ],
  };
}

const bySeed = (prefix: string) => seeded.filter((s) => s.id.startsWith(`${prefix}-`));

export const settlementRows: SettlementRow[] = [
  row("st-1", "u-jimin", bySeed("j1"), ago(60), "PAID", ago(58)),
  row("st-2", "u-jimin", bySeed("j2"), ago(3), "SCHEDULED"),
  row("st-3", "u-walker", bySeed("w1"), ago(3), "SCHEDULED"),
];

const linkedIds = () => new Set(settlementRows.flatMap((r) => r.saleIds));

function openSales(userId: string, now: number) {
  const linked = linkedIds();
  // 환불 대기 중인 판매를 정산하면 승인 뒤 같은 돈이 두 번 나감. 거절되면 다시 대상이 됨
  const open = salesOf(userId).filter((s) => !s.refunded && !s.refundPending && !linked.has(s.id));
  const ready = (s: LedgerSale) => Date.parse(s.soldAt) <= now - HOLD_DAYS * DAY;
  return { ready: open.filter(ready), waiting: open.filter((s) => !ready(s)) };
}

/** 다음 월 정산에 들어갈 금액. 최소 금액이 안 되면 다음 달로 넘어감 */
export function accrual(userId: string, now = Date.now()) {
  const { ready, waiting } = openSales(userId, now);
  const { share, withholding, amount, salesCount, salesAmount, fee } = totals(ready);
  return {
    minAmount: MIN_PAYOUT, holdDays: HOLD_DAYS, salesCount, salesAmount, fee, share, withholding, amount,
    pendingShare: totals(waiting).share, eligible: share >= MIN_PAYOUT,
  };
}

/** 판매가 있었던 크리에이터 */
export const creatorIds = () => [...new Set([...seeded.map((s) => s.userId), ...db.purchases.flatMap((p) => db.collections.find((c) => c.id === p.collectionId)?.ownerId ?? [])])];

/** 월 마감. 최소 금액을 넘긴 크리에이터만 정산을 만들고, 나머지는 그대로 이월 */
export function closeMonth(userIds: string[], now = Date.now()) {
  const created = userIds.filter((userId) => accrual(userId, now).eligible).map((userId, i) =>
    row(`st-${settlementRows.length + 1 + i}`, userId, openSales(userId, now).ready, new Date(now).toISOString(), "SCHEDULED"));
  settlementRows.push(...created);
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

/** 모두 가능할 때만 바꿈. 하나라도 안 되면 아무것도 바뀌지 않음 */
function selected(ids: string[], status: SettlementRow["status"], message: string) {
  const rows = [...new Set(ids)].map(find);
  if (!rows.length) throw new HttpError(400, "INVALID_INPUT", "정산을 골라 주세요.");
  if (rows.some((r) => r.status !== status)) throw new HttpError(409, "INVALID_STATUS", message);
  return rows;
}

/** 송금 파일에 담음. 담은 정산은 이체 중이 되어 다음 파일에 다시 들어가지 않음 */
export function startTransfer(ids: string[], hasAccount: (userId: string) => boolean, actor = "mock") {
  const rows = selected(ids, "SCHEDULED", "지급 대상이 아닌 정산이 있어요. 목록을 다시 확인해 주세요.");
  if (rows.some((r) => !hasAccount(r.userId))) throw new HttpError(400, "NO_ACCOUNT", "계좌가 없는 정산이 있어요.");
  const batchId = `tr-${new Set(settlementRows.map((r) => r.batchId).filter(Boolean)).size + 1}-${Date.now()}`;
  for (const r of rows) {
    r.status = "TRANSFERRING";
    r.batchId = batchId;
    record(r, actor, "FILE_CREATED", batchId);
  }
  return { batchId, count: rows.length, amount: rows.reduce((n, r) => n + r.amount, 0) };
}

export function markPaid(ids: string[], actor = "mock") {
  const rows = selected(ids, "TRANSFERRING", "이체 중이 아닌 정산이 있어요. 목록을 다시 확인해 주세요.");
  for (const r of rows) {
    r.status = "PAID";
    r.paidAt = new Date().toISOString();
    record(r, actor, "PAID", r.batchId);
  }
  return { count: rows.length };
}

export function processSettlement(id: string, action: string, actor = "mock", reason = "") {
  const found = find(id);
  const from = { HOLD: "SCHEDULED", RELEASE: "HELD", CANCEL_TRANSFER: "TRANSFERRING" }[action];
  if (!from) throw new HttpError(400, "INVALID_INPUT", "처리 방법을 확인해 주세요.");
  if (found.status !== from) throw new HttpError(409, "INVALID_STATUS", "이미 상태가 바뀐 정산이에요.");
  const why = reason.trim();
  if (action === "HOLD" && (why.length < 2 || why.length > 200)) throw new HttpError(400, "INVALID_INPUT", "보류 사유를 2자 이상 200자 이하로 적어 주세요.");
  found.status = action === "HOLD" ? "HELD" : "SCHEDULED";
  found.holdReason = action === "HOLD" ? why : null;
  record(found, actor, action as SettlementEvent["action"], action === "HOLD" ? why : found.batchId);
  if (action === "CANCEL_TRANSFER") found.batchId = null;
  return found;
}

/** 응답에는 묶인 판매 식별자와 내부 회원 식별자를 보내지 않음 */
export function publicRow(r: SettlementRow) {
  const { id, requestedAt, periodFrom, periodTo, salesCount, salesAmount, fee, withholding, amount, status, paidAt, batchId, holdReason } = r;
  return { id, requestedAt, periodFrom, periodTo, salesCount, salesAmount, fee, withholding, amount, status, paidAt, batchId, holdReason };
}
