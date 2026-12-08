import { rejectCollectionPurchase } from "../lib/collectionPurchase.ts";
import { buyerPurchase, canSellCollections, collectionDto, collectionMemberActive, collectionPlaceIds, db, findPlace, findUser, nextId } from "../db.ts";
import type { PurchaseRow } from "../fixtures/types.ts";
import { CREATOR_FEE_RATE } from "../feeRate.ts";
import { HttpError, type Ctx, type Route } from "../router.ts";
import { requireUser } from "./auth.ts";
import { blocksPurchaseAccess, processingStatusOf } from "./refundRules.ts";
import { settlementRows } from "./settlementLedger.ts";

interface MockPayment {
  orderId: string;
  amount: number;
  status: "READY" | "FAILED";
  purpose: "COLLECTION";
  targetId: string;
  orderName: string | null;
  paymentKey: string | null;
  approvedAt: null;
  purchaseId: null;
}

const paymentOrders = new Map<string, { userId: string; payment: MockPayment }>();

function payableCollection(userId: string, targetId: string) {
  const collection = db.collections.find((item) => item.id === targetId);
  if (!collection) throw new HttpError(404, "COLLECTION_NOT_FOUND", "컬렉션을 찾을 수 없어요.");
  if (collection.ownerId === userId) throw new HttpError(403, "SELF_COLLECTION_PURCHASE", "내 컬렉션은 구매할 수 없어요.");
  if (!collectionMemberActive(userId)) throw new HttpError(403, "BUYER_NOT_ACTIVE", "구매할 수 없는 계정 상태예요.");
  if (!canSellCollections(collection.ownerId)) {
    throw new HttpError(403, "CREATOR_SELLING_NOT_ALLOWED", "활동 중인 승인 크리에이터만 판매할 수 있어요.");
  }
  const { price } = collection;
  if (collection.hiddenAt || collection.visibility !== "PUBLIC" || !collection.saleEnabled || price == null) {
    throw new HttpError(409, "COLLECTION_NOT_ON_SALE", "판매 중인 컬렉션만 구매할 수 있어요.");
  }
  if (buyerPurchase(collection.id, userId).isPurchased) {
    throw new HttpError(409, "ALREADY_PURCHASED", "이미 구매한 컬렉션이에요.");
  }
  return { price, title: collection.title };
}

function preparePayment(ctx: Ctx): MockPayment {
  const userId = requireUser(ctx);
  const { purpose, targetId } = (ctx.body ?? {}) as Record<string, unknown>;
  if (purpose !== "COLLECTION" || typeof targetId !== "string" || !targetId.trim()) {
    throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
  }
  const { price, title } = payableCollection(userId, targetId);
  const orderId = nextId("mock-payment");
  const payment: MockPayment = {
    orderId, amount: price, status: "READY", purpose, targetId, orderName: title,
    paymentKey: null, approvedAt: null, purchaseId: null,
  };
  paymentOrders.set(orderId, { userId, payment });
  return payment;
}

function confirmPayment(ctx: Ctx): never {
  const userId = requireUser(ctx);
  const { orderId, paymentKey, amount } = (ctx.body ?? {}) as Record<string, unknown>;
  if (typeof orderId !== "string" || !orderId.trim() || typeof paymentKey !== "string" || !paymentKey.trim()
    || paymentKey.length > 200 || typeof amount !== "number" || !Number.isInteger(amount) || amount <= 0 || amount > 2_147_483_647) {
    throw new HttpError(400, "INVALID_INPUT", "입력값을 확인해 주세요.");
  }
  const order = paymentOrders.get(orderId);
  if (!order) throw new HttpError(404, "PAYMENT_NOT_FOUND", "결제 주문을 찾을 수 없어요.");
  if (order.userId !== userId) throw new HttpError(403, "PAYMENT_OWNER_MISMATCH", "내 결제 주문이 아니에요.");
  const { payment } = order;
  if (payment.status !== "READY") throw new HttpError(409, "PAYMENT_NOT_READY", "승인할 수 있는 주문이 아니에요.");
  if (payment.amount !== amount) throw new HttpError(409, "PAYMENT_AMOUNT_MISMATCH", "결제 금액이 주문 금액과 달라요.");
  if (payment.amount !== payableCollection(userId, payment.targetId).price) {
    throw new HttpError(409, "PAYMENT_PRICE_CHANGED", "판매 가격이 바뀌어 결제를 진행할 수 없어요.");
  }
  order.payment = { ...payment, status: "FAILED", paymentKey };
  throw new HttpError(409, "PAYMENT_FAILED", "Mock 환경에서는 토스 결제 승인을 지원하지 않아요.");
}

function listMyPayments(ctx: Ctx): MockPayment[] {
  const userId = requireUser(ctx);
  return [...paymentOrders.values()].reverse()
    .filter((order) => order.userId === userId)
    .map(({ payment }) => ({ ...payment, orderName: null }));
}

/*
 * 카드 결제 · 구매 내역 · 환불 신청.
 * 실제 서비스는 PG 결제창(카드 정보 입력)을 띄우고, 승인 결과(paymentKey)를 서버가 PG 승인 API로 확인합니다.
 * 컬렉션 결제 쓰기는 닫혀 있으며, 아래의 기존 구매·환불 확인용 기록은 유지합니다.
 */

const ago = (days: number) => new Date(Date.now() - days * 86_400_000).toISOString();

/** 구매 후 7일 안에만 환불 신청할 수 있습니다. */
export const REFUND_DAYS = 7;
// 화면 확인용 구매 기록: 다른 회원이 산 지민님 컬렉션. 하나는 환불 신청 상태라 관리자 환불 화면에 보입니다.
db.purchases.push(
  { id: "pur-1", userId: "u-minsu", collectionId: "c-jimin-hidden", amount: 1900, fee: Math.round(1900 * CREATOR_FEE_RATE), method: "CARD", card: { company: "신한카드", installment: 0 }, purchasedAt: ago(4), status: "PAID", refund: null },
  { id: "pur-2", userId: "u-haeun", collectionId: "c-jimin-hidden", amount: 1900, fee: Math.round(1900 * CREATOR_FEE_RATE), method: "CARD", card: { company: "현대카드", installment: 0 }, purchasedAt: ago(2), status: "REFUND_REQUESTED", refund: { reason: "WRONG_PURCHASE", detail: "다른 컬렉션과 헷갈려서 잘못 샀어요.", requestedAt: ago(1), processedAt: null, rejectReason: null } },
  { id: "pur-3", userId: "u-walker", collectionId: "c-jimin-hidden", amount: 1900, fee: Math.round(1900 * CREATOR_FEE_RATE), method: "CARD", card: { company: "국민카드", installment: 0 }, purchasedAt: ago(5), firstViewedAt: ago(4), status: "REFUND_REQUESTED", refund: { reason: "NOT_AS_DESCRIBED", detail: "소개와 달라요.", requestedAt: ago(1), processedAt: null, rejectReason: null } },
);

function purchaseOr404(ctx: Ctx) {
  const userId = requireUser(ctx);
  const purchase = db.purchases.find((p) => p.id === ctx.params.id && p.userId === userId);
  if (!purchase) throw new HttpError(404, "PURCHASE_NOT_FOUND", "구매 내역을 찾을 수 없어요.");
  return purchase;
}

const statusOf = (p: PurchaseRow) => p.status ?? "PAID";

export function refundDeadline(p: PurchaseRow) {
  return new Date(new Date(p.purchasedAt).getTime() + REFUND_DAYS * 86_400_000).toISOString();
}

/** 백엔드 구매 상태와 Mock 환불 화면에 필요한 값을 구분합니다. */
export function purchaseHistoryDto(p: PurchaseRow) {
  const c = db.collections.find((x) => x.id === p.collectionId);
  return {
    id: p.id,
    collectionId: p.collectionId,
    title: c?.title ?? null,
    sellerId: null,
    amount: p.amount,
    ...(p.fee !== undefined ? { feeAmount: p.fee } : {}),
    status: p.status === "REFUNDED" ? "REFUNDED" : "ACTIVE",
    firstViewedAt: p.firstViewedAt ?? null,
    purchasedAt: p.purchasedAt,
    refundInfo: memberRefundDto(p),
  };
}

function memberRefundDto(p: PurchaseRow) {
  const { id, amount, purchasedAt, status, processingStatus, refundDeadline, refundable, settled, collection, refund } = purchaseDto(p);
  return { id, amount, purchasedAt, status, processingStatus, refundDeadline, refundable, settled, collection, refund,
    firstViewedAt: p.firstViewedAt ?? null };
}

function snapshotDto(p: PurchaseRow, open = false) {
  if (p.status === "REFUNDED" || processingStatusOf(p) === "COMPLETED") {
    throw new HttpError(403, "PURCHASE_SNAPSHOT_CLOSED", "환불된 구매는 콘텐츠를 볼 수 없어요.");
  }
  if (blocksPurchaseAccess(p)) throw new HttpError(409, "REFUND_BLOCKED", "환불을 확인하는 동안 콘텐츠를 열 수 없어요.");
  const c = db.collections.find((x) => x.id === p.collectionId);
  // 관리자 숨김만 막음. 판매자 정지 · 탈퇴, 컬렉션 삭제 · 무료 전환 뒤에는 계속 열람 (#352)
  if (c?.hiddenAt) throw new HttpError(403, "PURCHASE_SNAPSHOT_HIDDEN", "운영 정책에 따라 지금은 볼 수 없는 컬렉션이에요.");
  const places = c
    ? collectionPlaceIds(c).flatMap((id, position) => {
        const place = findPlace(id);
        return place
          ? [{ position, name: place.name, address: place.address, category: place.category, imageUrl: place.imageUrl }]
          : [];
      })
    : [];
  if (open && !p.firstViewedAt) p.firstViewedAt = new Date().toISOString();
  return {
    purchaseId: p.id,
    versionId: 1,
    versionNo: 1,
    title: c?.title ?? null,
    description: c?.description ?? null,
    firstViewedAt: p.firstViewedAt ?? null,
    placeCount: places.length,
    ...(p.firstViewedAt ? { places } : {}),
  };
}

export function purchaseDto(p: PurchaseRow) {
  const c = db.collections.find((x) => x.id === p.collectionId);
  const status = statusOf(p);
  const settled = settlementRows.some((row) => row.saleIds.includes(p.id));
  return {
    id: p.id,
    collection: c
      ? { id: c.id, title: c.title, coverImageUrl: collectionDto(c).coverImageUrl, ownerNickname: findUser(c.ownerId)?.nickname ?? "", ownerUsername: findUser(c.ownerId)?.username ?? "" }
      : null,
    buyer: (() => {
      const u = findUser(p.userId);
      return u ? { username: u.username, nickname: u.nickname } : null;
    })(),
    amount: p.amount,
    method: p.method,
    card: p.card ?? null,
    purchasedAt: p.purchasedAt,
    status,
    processingStatus: processingStatusOf(p),
    refundDeadline: refundDeadline(p),
    settled,
    refundable: status === "PAID" && !p.refund && !settled && !p.firstViewedAt && Date.now() < new Date(refundDeadline(p)).getTime(),
    viewed: !!p.firstViewedAt,
    // 처리한 관리자는 구매자에게 보내지 않음
    refund: p.refund ? { reason: p.refund.reason, detail: p.refund.detail, requestedAt: p.refund.requestedAt, processedAt: p.refund.processedAt, rejectReason: p.refund.rejectReason } : null,
  };
}

export const paymentRoutes: Route[] = [
  { method: "POST", path: "/api/v1/payments/orders", handler: rejectCollectionPurchase, includeErrorStatus: true },
  { method: "POST", path: "/api/v1/payments/prepare", handler: preparePayment, includeErrorStatus: true },
  { method: "POST", path: "/api/v1/payments/confirm", handler: confirmPayment, includeErrorStatus: true },
  { method: "GET", path: "/api/v1/me/payments", handler: listMyPayments, includeErrorStatus: true },
  {
    method: "GET",
    path: "/api/v1/me/purchases",
    includeErrorStatus: true,
    handler: (ctx) => {
      const userId = requireUser(ctx);
      return db.purchases
        .filter((p) => p.userId === userId)
        .sort((a, b) => b.purchasedAt.localeCompare(a.purchasedAt))
        .map(purchaseHistoryDto);
    },
  },
  {
    method: "GET",
    path: "/api/v1/me/purchases/:id/snapshot",
    includeErrorStatus: true,
    handler: (ctx) => snapshotDto(purchaseOr404(ctx)),
  },
  {
    method: "POST",
    path: "/api/v1/me/purchases/:id/snapshot/open",
    includeErrorStatus: true,
    handler: (ctx) => snapshotDto(purchaseOr404(ctx), true),
  },
  {
    method: "GET",
    path: "/api/v1/me/purchases/:id",
    includeErrorStatus: true,
    handler: (ctx) => purchaseHistoryDto(purchaseOr404(ctx)),
  },
  {
    method: "GET",
    path: "/api/v1/purchases/:id/refunds",
    includeErrorStatus: true,
    handler: (ctx) => memberRefundDto(purchaseOr404(ctx)),
  },
  {
    method: "POST",
    path: "/api/v1/purchases/:id/refunds",
    includeErrorStatus: true,
    delay: 500,
    handler: (ctx) => {
      const p = purchaseOr404(ctx);
      const { reason, detail = "" } = ctx.body ?? {};
      if (!["WRONG_PURCHASE", "NOT_AS_DESCRIBED", "CLOSED_PLACES", "DUPLICATE", "ETC"].includes(reason)
          || (detail !== null && (typeof detail !== "string" || detail.length > 300))) {
        throw new HttpError(400, "INVALID_INPUT", "환불 사유와 상세 내용을 확인해 주세요.");
      }
      if (!memberRefundDto(p).refundable) throw new HttpError(409, "REFUND_BLOCKED", "현재 구매 상태에서는 이 요청을 처리할 수 없어요.");
      p.status = "REFUND_REQUESTED";
      p.refund = { reason, detail: detail ?? "", requestedAt: new Date().toISOString(), processedAt: null, rejectReason: null };
      return memberRefundDto(p);
    },
  },
];
