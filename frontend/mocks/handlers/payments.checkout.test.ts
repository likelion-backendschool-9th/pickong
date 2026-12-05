import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { collectionDto, db, ME_ID } from "../db.ts";
import type { CollectionRow } from "../fixtures/types.ts";
import { HttpError, type Ctx } from "../router.ts";
import { paymentRoutes } from "./payments.ts";

vi.mock("./auth.ts", () => ({
  requireUser: ({ cookies }: Ctx) => {
    if (!cookies.fixtureUser) throw new HttpError(401, "UNAUTHORIZED", "로그인이 필요해요.");
    return cookies.fixtureUser;
  },
}));

const sellerId = db.users.find(({ id }) => id !== ME_ID)!.id;
const collection: CollectionRow = {
  id: "mock-checkout-collection", ownerId: sellerId, title: "테스트 컬렉션", description: "",
  coverImageUrl: null, visibility: "PUBLIC", pinColor: "GREEN", createdAt: "2026-01-01T00:00:00Z",
  price: 1500, saleEnabled: true,
};

function request(method: "GET" | "POST", path: string, body: unknown = null, userId = ME_ID) {
  const route = paymentRoutes.find((item) => item.method === method && item.path === path)!;
  return route.handler({ params: {}, query: new URLSearchParams(), body, headers: {}, cookies: { fixtureUser: userId } });
}

function prepare() {
  return request("POST", "/api/v1/payments/prepare", {
    purpose: "COLLECTION", targetId: collection.id, amount: 1,
  }) as { orderId: string; amount: number };
}

describe("Mock 결제 계약", () => {
  beforeEach(() => {
    db.collections.push({ ...collection });
    db.creatorQualifications[sellerId] = "APPROVED";
  });

  afterEach(() => {
    db.collections = db.collections.filter(({ id }) => id !== collection.id);
    delete db.creatorQualifications[sellerId];
  });

  it("서버 가격으로 준비하고 내 주문만 조회하며 실제 결제 버튼은 열지 않는다", () => {
    const ready = prepare();
    expect(ready).toEqual({
      orderId: expect.stringMatching(/^mock-payment-/), amount: 1500, status: "READY", purpose: "COLLECTION",
      targetId: collection.id, orderName: collection.title, paymentKey: null, approvedAt: null, purchaseId: null,
    });
    expect(request("GET", "/api/v1/me/payments")).toContainEqual({ ...ready, orderName: null });
    expect(request("GET", "/api/v1/me/payments", null, sellerId)).toEqual([]);
    expect(collectionDto({ ...collection }, ME_ID).canPurchase).toBe(false);
  });

  it("다른 사용자의 주문과 금액 불일치를 먼저 막고 승인 불가를 명시한다", () => {
    const { orderId, amount } = prepare();
    const body = { orderId, amount, paymentKey: "mock-key" };
    expect(() => request("POST", "/api/v1/payments/confirm", body, sellerId))
      .toThrow(expect.objectContaining({ status: 403, code: "PAYMENT_OWNER_MISMATCH" }));
    expect(() => request("POST", "/api/v1/payments/confirm", { ...body, amount: amount + 1 }))
      .toThrow(expect.objectContaining({ status: 409, code: "PAYMENT_AMOUNT_MISMATCH" }));
    expect(() => request("POST", "/api/v1/payments/confirm", body))
      .toThrow(expect.objectContaining({ status: 409, code: "PAYMENT_FAILED" }));
    expect(request("GET", "/api/v1/me/payments")).toContainEqual(expect.objectContaining({
      orderId, status: "FAILED", approvedAt: null, purchaseId: null,
    }));
    expect(db.purchases.some(({ collectionId }) => collectionId === collection.id)).toBe(false);
  });

  it("잘못된 요청과 인증 없는 요청은 계약에 맞게 거절한다", () => {
    expect(() => request("POST", "/api/v1/payments/prepare", { purpose: "COLLECTION" }))
      .toThrow(expect.objectContaining({ status: 400, code: "INVALID_INPUT" }));
    expect(() => request("GET", "/api/v1/me/payments", null, ""))
      .toThrow(expect.objectContaining({ status: 401, code: "UNAUTHORIZED" }));
  });
});
