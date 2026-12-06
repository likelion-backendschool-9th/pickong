import { describe, expect, it, vi } from "vitest";
import {
  claimConfirm, clearPendingOrder, confirmFailureKind, failCopy, outcomeAfterConfirm, parseSuccessQuery,
  readPendingOrder, rememberPendingOrder,
} from "./paymentFlow";

describe("결제 성공 주소", () => {
  it("필수 값이 없으면 승인하지 않습니다", () => {
    expect(parseSuccessQuery(new URLSearchParams("orderId=p1&amount=500"))).toBeNull();
    expect(parseSuccessQuery(new URLSearchParams("paymentKey=pay&orderId=p1&amount=0"))).toBeNull();
  });

  it("서버 금액으로 쓸 수 있는 값만 받습니다", () => {
    expect(parseSuccessQuery(new URLSearchParams("paymentKey=pay&orderId=p1&amount=500"))).toEqual({
      paymentKey: "pay", orderId: "p1", amount: 500,
    });
  });
});

describe("승인 결과", () => {
  it("구매 번호가 있는 승인만 스냅샷으로 봅니다", () => {
    expect(outcomeAfterConfirm({
      orderId: "p1", amount: 500, status: "APPROVED", purpose: "COLLECTION",
      targetId: "col", orderName: "제목", paymentKey: "pay", approvedAt: null, purchaseId: 15,
    })).toBe("purchase");
  });

  it("확인 중과 실패는 구매 완료가 아닙니다", () => {
    const base = {
      orderId: "p1", amount: 500, purpose: "COLLECTION", targetId: "col",
      orderName: null, paymentKey: "pay", approvedAt: null, purchaseId: null,
    };
    expect(outcomeAfterConfirm({ ...base, status: "APPROVING" })).toBe("pending");
    expect(outcomeAfterConfirm({ ...base, status: "FAILED" })).toBe("failed");
    expect(outcomeAfterConfirm({ ...base, status: "APPROVED" })).toBe("incomplete");
  });

  it("불명확한 승인은 다시 확인만 합니다", () => {
    expect(confirmFailureKind("PAYMENT_RESULT_UNKNOWN")).toBe("pending");
    expect(confirmFailureKind("PAYMENT_IN_PROGRESS")).toBe("pending");
    expect(confirmFailureKind("PAYMENT_AMOUNT_MISMATCH")).toBe("mismatch");
    expect(confirmFailureKind("PAYMENT_FAILED")).toBe("failed");
  });
});

describe("승인 요청은 한 번만 자동으로 시작합니다", () => {
  it("같은 결제 키의 재진입은 자동 승인을 다시 보내지 않습니다", () => {
    const memory = new Map<string, string>();
    vi.stubGlobal("sessionStorage", {
      getItem: (key: string) => memory.get(key) ?? null,
      setItem: (key: string, value: string) => memory.set(key, value),
    });
    expect(claimConfirm("p1", "pay")).toBe(true);
    expect(claimConfirm("p1", "pay")).toBe(false);
    expect(claimConfirm("p1", "other")).toBe(true);
  });
});

describe("결제 실패 주소", () => {
  it("취소와 실패를 구분하고 PG 문장은 쓰지 않습니다", () => {
    expect(failCopy("PAY_PROCESS_CANCELED").title).toBe("결제를 취소했어요");
    expect(failCopy("REJECT_CARD_COMPANY").description).not.toContain("REJECT");
  });
});
describe("pending checkout storage", () => {
  it("keeps a different order and clears only the completed order", () => {
    const values = new Map<string, string>();
    vi.stubGlobal("sessionStorage", {
      getItem: (key: string) => values.get(key),
      setItem: (key: string, value: string) => values.set(key, value),
      removeItem: (key: string) => values.delete(key),
    });
    try {
      const order = { orderId: "order-a", collectionId: "collection-1", amount: 500 };
      rememberPendingOrder(order);
      clearPendingOrder("order-b");
      expect(readPendingOrder()).toEqual(order);
      clearPendingOrder("order-a");
      expect(readPendingOrder()).toBeNull();
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("reads safely without storage and deduplicates confirm when storage is blocked", () => {
    vi.stubGlobal("sessionStorage", undefined);
    try {
      expect(readPendingOrder()).toBeNull();
      vi.stubGlobal("sessionStorage", {
        getItem: () => { throw new DOMException("Blocked", "SecurityError"); },
        setItem: () => { throw new DOMException("Blocked", "SecurityError"); },
      });
      expect(readPendingOrder()).toBeNull();
      expect(() => rememberPendingOrder({ orderId: "blocked", collectionId: "one", amount: 500 })).not.toThrow();
      expect(claimConfirm("blocked", "payment")).toBe(true);
      expect(claimConfirm("blocked", "payment")).toBe(false);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
