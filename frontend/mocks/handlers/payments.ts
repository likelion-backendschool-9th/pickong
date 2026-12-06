import { rejectCollectionPurchase } from "../lib/collectionPurchase.ts";
import { collectionDto, db, findUser, ME_ID } from "../db.ts";
import type { PurchaseRow } from "../fixtures/types.ts";
import { HttpError, notFound, type Route } from "../router.ts";
import { CREATOR_FEE_RATE } from "../feeRate.ts";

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

const purchaseOr404 = (id: string) => db.purchases.find((p) => p.id === id && p.userId === ME_ID) ?? notFound("구매 내역");

const statusOf = (p: PurchaseRow) => p.status ?? "PAID";

export function refundDeadline(p: PurchaseRow) {
  return new Date(new Date(p.purchasedAt).getTime() + REFUND_DAYS * 86_400_000).toISOString();
}

export function purchaseDto(p: PurchaseRow) {
  const c = db.collections.find((x) => x.id === p.collectionId);
  const status = statusOf(p);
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
    refundDeadline: refundDeadline(p),
    refundable: status === "PAID" && !p.firstViewedAt && Date.now() < new Date(refundDeadline(p)).getTime(),
    viewed: !!p.firstViewedAt,
    // 처리한 관리자는 구매자에게 보내지 않음
    refund: p.refund ? { reason: p.refund.reason, detail: p.refund.detail, requestedAt: p.refund.requestedAt, processedAt: p.refund.processedAt, rejectReason: p.refund.rejectReason } : null,
  };
}

export const paymentRoutes: Route[] = [
  { method: "POST", path: "/api/v1/payments/orders", handler: rejectCollectionPurchase, includeErrorStatus: true },
  { method: "POST", path: "/api/v1/payments/confirm", handler: rejectCollectionPurchase, includeErrorStatus: true },
  {
    method: "GET",
    path: "/api/v1/me/purchases",
    handler: () =>
      db.purchases
        .filter((p) => p.userId === ME_ID)
        .sort((a, b) => b.purchasedAt.localeCompare(a.purchasedAt))
        .map(purchaseDto),
  },
  { method: "GET", path: "/api/v1/me/purchases/:id", handler: ({ params }) => purchaseDto(purchaseOr404(params.id)) },
  {
    method: "POST",
    path: "/api/v1/purchases/:id/refunds",
    delay: 500,
    handler: ({ params, body }) => {
      const p = purchaseOr404(params.id);
      const dto = purchaseDto(p);
      if (dto.status !== "PAID") throw new HttpError(409, "ALREADY_REQUESTED", "이미 환불을 신청한 구매예요.");
      if (dto.viewed) throw new HttpError(400, "REFUND_VIEWED", "장소 목록을 연 구매는 환불할 수 없어요.");
      if (!dto.refundable) throw new HttpError(400, "REFUND_EXPIRED", `구매 후 ${REFUND_DAYS}일이 지나 환불할 수 없어요.`);
      const reason = String(body?.reason ?? "");
      if (!reason) throw new HttpError(400, "INVALID_INPUT", "환불 사유를 골라 주세요.");
      p.status = "REFUND_REQUESTED";
      p.refund = { reason, detail: String(body?.detail ?? "").slice(0, 300), requestedAt: new Date().toISOString(), processedAt: null, rejectReason: null };
      return purchaseDto(p);
    },
  },
];
