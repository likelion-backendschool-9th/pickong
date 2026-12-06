import { afterEach, describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { paymentRoutes } from "./payments.ts";
import type { Ctx } from "../router.ts";

const ctx = (id?: string): Ctx => ({ params: id ? { id } : {}, query: new URLSearchParams(), body: null, headers: {}, cookies: {} });

const route = (method: "GET" | "POST", path: string) => paymentRoutes.find((item) => item.method === method && item.path === path)!;

describe("구매 내역 mock", () => {
  const id = "pur-step10";

  afterEach(() => {
    db.purchases = db.purchases.filter((purchase) => purchase.id !== id);
  });

  it("Real 계약과 같은 목록을 주고 결제 내부 값은 넣지 않는다", () => {
    db.purchases.push({
      id,
      userId: ME_ID,
      collectionId: "missing-collection",
      amount: 1500,
      method: "CARD",
      card: { company: "신한카드", installment: 0 },
      purchasedAt: "2026-12-04T00:00:00.000Z",
      status: "PAID",
    });
    const listed = route("GET", "/api/v1/me/purchases").handler(ctx()) as Array<Record<string, unknown>>;
    const mine = listed.find((item) => item.id === id);
    expect(mine).toMatchObject({ id, title: null, amount: 1500, status: "ACTIVE", firstViewedAt: null });
    expect(mine).not.toHaveProperty("paymentKey");
    expect(mine).not.toHaveProperty("method");
    expect(mine).not.toHaveProperty("refundable");
  });

  it("환불된 구매의 스냅샷은 막고, 열람 시각은 POST에서만 기록한다", () => {
    db.purchases.push({
      id,
      userId: ME_ID,
      collectionId: "missing-collection",
      amount: 1500,
      method: "TEST",
      purchasedAt: "2026-12-04T00:00:00.000Z",
      status: "REFUNDED",
    });
    expect(() => route("GET", "/api/v1/me/purchases/:id/snapshot").handler(ctx(id))).toThrowError(
      expect.objectContaining({ code: "PURCHASE_SNAPSHOT_CLOSED" }),
    );
    db.purchases.find((purchase) => purchase.id === id)!.status = "PAID";
    const read = route("GET", "/api/v1/me/purchases/:id/snapshot").handler(ctx(id)) as { firstViewedAt: string | null; places: unknown[] };
    expect(read.firstViewedAt).toBeNull();
    expect(db.purchases.find((purchase) => purchase.id === id)?.firstViewedAt ?? null).toBeNull();
    const opened = route("POST", "/api/v1/me/purchases/:id/snapshot/open").handler(ctx(id)) as { firstViewedAt: string };
    const again = route("POST", "/api/v1/me/purchases/:id/snapshot/open").handler(ctx(id)) as { firstViewedAt: string };
    expect(opened.firstViewedAt).toBeTruthy();
    expect(again.firstViewedAt).toBe(opened.firstViewedAt);
    expect(read.places).toEqual([]);
  });

  it("환불 신청 상태와 저장 수수료를 실제 구매 상태와 구분해 조회한다", () => {
    db.purchases.push({
      id, userId: ME_ID, collectionId: "missing-collection", amount: 1500, fee: 420,
      method: "TEST", purchasedAt: new Date().toISOString(), status: "PAID",
    });
    const detail = route("GET", "/api/v1/me/purchases/:id");
    expect(detail.handler(ctx(id))).toMatchObject({
      status: "ACTIVE", feeAmount: 420, firstViewedAt: null,
      mockRefund: { status: "PAID", refundable: true, refund: null },
    });

    route("POST", "/api/v1/purchases/:id/refunds").handler({ ...ctx(id), body: { reason: "WRONG_PURCHASE" } });
    expect(detail.handler(ctx(id))).toMatchObject({
      status: "ACTIVE", feeAmount: 420, firstViewedAt: null,
      mockRefund: { status: "REFUND_REQUESTED", refundable: false, refund: { reason: "WRONG_PURCHASE" } },
    });
  });
});
