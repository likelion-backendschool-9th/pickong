import { describe, expect, it, vi } from "vitest";

const post = vi.fn();
vi.mock("@/shared/api/http", () => ({ http: { post } }));

const { confirmPayment, preparePayment, snapshotPathAfterPayment } = await import("./paymentApi");

describe("결제 API 계약", () => {
  it("준비 요청은 purpose와 targetId만 보냅니다", async () => {
    post.mockResolvedValueOnce({ orderId: "p1", status: "READY", purchaseId: null });
    await preparePayment({ purpose: "COLLECTION", targetId: "collection-1" });
    expect(post).toHaveBeenCalledWith("/payments/prepare", { purpose: "COLLECTION", targetId: "collection-1" });
  });

  it("승인 요청은 orderId, paymentKey, amount만 보냅니다", async () => {
    post.mockResolvedValueOnce({ status: "APPROVED", purpose: "COLLECTION", purchaseId: 15 });
    await confirmPayment({ orderId: "p1", paymentKey: "pay-key", amount: 500 });
    expect(post).toHaveBeenCalledWith("/payments/confirm", { orderId: "p1", paymentKey: "pay-key", amount: 500 });
  });
});

describe("snapshotPathAfterPayment", () => {
  it("승인된 컬렉션 구매만 스냅샷으로 보냅니다", () => {
    expect(snapshotPathAfterPayment({ status: "APPROVED", purpose: "COLLECTION", purchaseId: 15 })).toBe("/purchases/15/snapshot");
  });

  it("구매 ID가 없으면 이동하지 않습니다", () => {
    expect(snapshotPathAfterPayment({ status: "APPROVED", purpose: "COLLECTION", purchaseId: null })).toBeNull();
  });

  it("컬렉션 결제가 아니면 이동하지 않습니다", () => {
    expect(snapshotPathAfterPayment({ status: "APPROVED", purpose: "OTHER", purchaseId: 15 })).toBeNull();
  });

  it("승인이 아니면 이동하지 않습니다", () => {
    expect(snapshotPathAfterPayment({ status: "FAILED", purpose: "COLLECTION", purchaseId: 15 })).toBeNull();
    expect(snapshotPathAfterPayment({ status: "READY", purpose: "COLLECTION", purchaseId: 15 })).toBeNull();
  });
});
