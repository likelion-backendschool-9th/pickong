import { afterEach, describe, expect, it, vi } from "vitest";
import { db, ME_ID } from "../db.ts";
import { settlementRows } from "./settlementLedger.ts";
import { adminRoutes } from "./admin.ts";
import { adminAuthRoutes } from "./adminAuth.ts";
import { paymentRoutes } from "./payments.ts";
import { HttpError, RawResponse, type Ctx } from "../router.ts";

vi.mock("./auth.ts", () => ({
  requireUser: ({ cookies }: Ctx) => {
    if (!cookies.fixtureUser) throw new HttpError(401, "UNAUTHORIZED", "로그인이 필요해요.");
    return cookies.fixtureUser;
  },
}));

const ctx = (id?: string, userId = ME_ID): Ctx => ({
  params: id ? { id } : {}, query: new URLSearchParams(), body: null, headers: {}, cookies: { fixtureUser: userId },
});

const route = (method: "GET" | "POST", path: string) => paymentRoutes.find((item) => item.method === method && item.path === path)!;

describe("구매 내역 mock", () => {
  const id = "pur-step10";

  afterEach(() => {
    vi.useRealTimers();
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
      collectionId: "c-jimin-hidden",
      amount: 1500,
      method: "TEST",
      purchasedAt: "2026-12-04T00:00:00.000Z",
      status: "REFUNDED",
    });
    expect(() => route("GET", "/api/v1/me/purchases/:id/snapshot").handler(ctx(id))).toThrowError(
      expect.objectContaining({ code: "PURCHASE_SNAPSHOT_CLOSED" }),
    );
    expect(() => route("POST", "/api/v1/me/purchases/:id/snapshot/open").handler(ctx(id))).toThrowError(
      expect.objectContaining({ status: 403, code: "PURCHASE_SNAPSHOT_CLOSED" }),
    );
    db.purchases.find((purchase) => purchase.id === id)!.status = "PAID";
    const read = route("GET", "/api/v1/me/purchases/:id/snapshot");
    const open = route("POST", "/api/v1/me/purchases/:id/snapshot/open");
    for (const request of [read, open]) {
      expect(() => request.handler(ctx(id, "other-buyer"))).toThrowError(expect.objectContaining({ status: 404, code: "PURCHASE_NOT_FOUND" }));
    }
    const meta = read.handler(ctx(id)) as { placeCount: number };
    expect(meta).toMatchObject({ firstViewedAt: null });
    expect(meta.placeCount).toBeGreaterThan(0);
    expect(meta).not.toHaveProperty("places");
    expect(read.handler(ctx(id))).toEqual(meta);
    expect(db.purchases.find((purchase) => purchase.id === id)?.firstViewedAt ?? null).toBeNull();
    const opened = open.handler(ctx(id)) as { firstViewedAt: string; places: unknown[] };
    expect(opened.firstViewedAt).toBeTruthy();
    expect(opened.places).toHaveLength(meta.placeCount);
    expect(open.handler(ctx(id))).toEqual(opened);
    expect(read.handler(ctx(id))).toEqual(opened);
  });

  it("관리자가 숨긴 컬렉션만 막고, 열람 장소에는 사진을 담는다", () => {
    db.purchases.push({
      id, userId: ME_ID, collectionId: "c-jimin-hidden", amount: 1500,
      method: "TEST", purchasedAt: "2026-12-04T00:00:00.000Z", status: "PAID",
    });
    const collection = db.collections.find((c) => c.id === "c-jimin-hidden")!;
    const read = route("GET", "/api/v1/me/purchases/:id/snapshot");
    const open = route("POST", "/api/v1/me/purchases/:id/snapshot/open");
    try {
      collection.hiddenAt = "2026-12-05T00:00:00.000Z";
      for (const request of [read, open]) {
        expect(() => request.handler(ctx(id))).toThrowError(
          expect.objectContaining({ status: 403, code: "PURCHASE_SNAPSHOT_HIDDEN" }),
        );
      }
      expect(db.purchases.find((purchase) => purchase.id === id)?.firstViewedAt ?? null).toBeNull();
    } finally {
      collection.hiddenAt = null;
    }
    const opened = open.handler(ctx(id)) as { places: Array<Record<string, unknown>> };
    expect(opened.places.length).toBeGreaterThan(0);
    expect(opened.places.every((place) => "imageUrl" in place)).toBe(true);
  });

  it("환불 신청 상태와 저장 수수료를 실제 구매 상태와 구분해 조회한다", () => {
    db.purchases.push({
      id, userId: ME_ID, collectionId: "missing-collection", amount: 1500, fee: 420,
      method: "TEST", purchasedAt: new Date().toISOString(), status: "PAID",
    });
    const detail = route("GET", "/api/v1/me/purchases/:id");
    expect(detail.handler(ctx(id))).toMatchObject({
      status: "ACTIVE", feeAmount: 420, firstViewedAt: null,
      refundInfo: { status: "PAID", refundable: true, refund: null },
    });

    route("POST", "/api/v1/purchases/:id/refunds").handler({ ...ctx(id), body: { reason: "WRONG_PURCHASE" } });
    expect(detail.handler(ctx(id))).toMatchObject({
      status: "ACTIVE", feeAmount: 420, firstViewedAt: null,
      refundInfo: { status: "REFUND_REQUESTED", refundable: false, refund: { reason: "WRONG_PURCHASE" } },
    });
  });

  it("정산에 포함된 구매의 환불을 차단하고 저장된 수수료를 유지한다", () => {
    db.purchases.push({
      id, userId: ME_ID, collectionId: "missing-collection", amount: 1500, fee: 420,
      method: "TEST", purchasedAt: new Date().toISOString(), status: "PAID",
    });
    const saleIds = settlementRows[0].saleIds;
    saleIds.push(id);
    try {
      expect(route("GET", "/api/v1/me/purchases/:id").handler(ctx(id))).toMatchObject({
        feeAmount: 420, refundInfo: { refundable: false, settled: true },
      });
      const request = { ...ctx(id), body: { reason: "WRONG_PURCHASE" } };
      expect(() => route("POST", "/api/v1/purchases/:id/refunds").handler(request)).toThrowError(
        expect.objectContaining({ status: 409, code: "REFUND_BLOCKED" }),
      );
    } finally {
      saleIds.pop();
    }
  });
  it("실제 서버와 같은 GET/POST 회원 계약과 168시간 경계를 적용한다", () => {
    vi.useFakeTimers();
    const paidAt = new Date("2026-12-01T12:00:00Z");
    db.purchases.push({ id, userId: ME_ID, collectionId: "c-jimin-hidden", amount: 1900, fee: 627,
      method: "CARD", purchasedAt: paidAt.toISOString(), status: "PAID" });
    const path = "/api/v1/purchases/:id/refunds";
    const reason = { reason: "DUPLICATE", detail: "중복 결제" };
    vi.setSystemTime(new Date("2026-12-08T12:00:00Z"));
    expect(route("GET", path).handler(ctx(id))).toMatchObject({ refundable: false, refund: null, processingStatus: null });
    expect(() => route("POST", path).handler({ ...ctx(id), body: reason }))
      .toThrowError(expect.objectContaining({ status: 409, code: "REFUND_BLOCKED" }));
    vi.setSystemTime(new Date("2026-12-08T11:59:59.999Z"));
    expect(route("POST", path).handler({ ...ctx(id), body: reason })).toMatchObject({
      processingStatus: "REQUESTED", refund: reason, refundable: false,
    });
    expect(() => route("GET", path).handler(ctx(id, "other")))
      .toThrowError(expect.objectContaining({ status: 404 }));
  });

  it("관리자 승인·반려·202와 처리 중 콘텐츠 제한을 같은 상태로 표현한다", async () => {
    const paidAt = new Date(Date.now() - 3 * 86_400_000).toISOString();
    const login = adminAuthRoutes.find((r) => r.path.endsWith("/auth/login"))!;
    const session = await login.handler({ ...ctx(), body: { username: "mock-operator", password: "mock-admin" },
      cookies: { "XSRF-TOKEN": "fixture" }, headers: { "x-xsrf-token": "fixture" } }) as RawResponse;
    const [entry] = session.headers["Set-Cookie"];
    const sid = entry.split(";")[0].replace("pickong_admin_sid=", "");
    const admin = { ...ctx(), params: { purchaseId: id }, cookies: { pickong_admin_sid: sid, "XSRF-TOKEN": "fixture" },
      headers: { "x-xsrf-token": "fixture" } };
    const process = adminRoutes.find((r) => r.path.endsWith("/admin/refunds/:purchaseId"))!;
    const row = { id, userId: ME_ID, collectionId: "c-jimin-hidden", amount: 1900, method: "CARD" as const,
      purchasedAt: paidAt, status: "REFUND_REQUESTED" as const,
      refund: { reason: "DUPLICATE", detail: "", requestedAt: paidAt, processedAt: null, rejectReason: null } };
    db.purchases.push({ ...row, refund: { ...row.refund, processingStatus: "CANCEL_UNKNOWN" } });
    const read = route("GET", "/api/v1/me/purchases/:id/snapshot");
    expect(() => read.handler(ctx(id))).toThrowError(expect.objectContaining({ status: 409, code: "REFUND_BLOCKED" }));
    expect(await process.handler({ ...admin, body: { approve: true } })).toMatchObject({ status: 202 });
    db.purchases[db.purchases.length - 1] = { ...row };
    expect(await process.handler({ ...admin, body: { approve: false, rejectReason: "반려 사유" } })).toMatchObject({
      processingStatus: "REJECTED", refund: { rejectReason: "반려 사유" },
    });
    expect(read.handler(ctx(id))).toMatchObject({ firstViewedAt: null });
    db.purchases[db.purchases.length - 1] = { ...row };
    expect(await process.handler({ ...admin, body: { approve: true } })).toMatchObject({ processingStatus: "COMPLETED" });
    expect(() => process.handler({ ...admin, body: { approve: true } })).toThrowError(expect.objectContaining({ status: 409, code: "REFUND_BLOCKED" }));
    expect(() => read.handler(ctx(id))).toThrowError(expect.objectContaining({ status: 403 }));
    db.purchases[db.purchases.length - 1] = { ...row, refund: { ...row.refund, processingStatus: "PROCESSING" } };
    expect(() => process.handler({ ...admin, body: { approve: true } })).toThrowError(expect.objectContaining({ status: 409, code: "REFUND_BLOCKED" }));
  });

});
