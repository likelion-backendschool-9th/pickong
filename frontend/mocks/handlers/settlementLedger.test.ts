import { describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { accrual, closeMonth, markPaid, processSettlement, startTransfer, withholdingOf } from "./settlementLedger.ts";

describe("월 정산 mock", () => {
  it("원천징수는 소득세와 지방소득세를 각각 10원 미만 버림", () => {
    expect([withholdingOf(100_000), withholdingOf(158_400), withholdingOf(0)]).toEqual([3300, 5220, 0]);
  });

  it("최소 금액을 넘긴 크리에이터만 정산을 만들고 같은 판매는 다시 담지 않는다", () => {
    expect(accrual("u-jimin").eligible).toBe(false);
    const before = accrual(ME_ID);
    const created = closeMonth([ME_ID, "u-jimin"]);
    expect(created.map((r) => [r.userId, r.amount])).toEqual([[ME_ID, before.amount]]);
    expect(accrual(ME_ID).share).toBe(0);
    expect(closeMonth([ME_ID])).toEqual([]);
  });

  it("환불 대기 중인 판매는 마감에 넣지 않고, 거절되면 다시 대상이 된다", () => {
    const own = db.collections.find((c) => c.ownerId === "u-walker") ?? db.collections.find((c) => c.ownerId === "u-jimin")!;
    const before = accrual(own.ownerId).salesCount;
    const row = { id: "pur-test", userId: "u-minsu", collectionId: own.id, amount: 5000, method: "CARD" as const, purchasedAt: new Date(Date.now() - 30 * 86_400_000).toISOString(), status: "REFUND_REQUESTED" as const, refund: null };
    db.purchases.push(row);
    try {
      expect(accrual(own.ownerId).salesCount).toBe(before);
      Object.assign(row, { status: "REFUND_REJECTED" });
      expect(accrual(own.ownerId).salesCount).toBe(before + 1);
    } finally {
      db.purchases.splice(db.purchases.findIndex((p) => p.id === row.id), 1);
    }
  });

  it("보류는 사유가 있어야 하고 처리할 때마다 기록이 남는다", () => {
    expect(() => processSettlement("st-3", "HOLD", "op", " ")).toThrow("보류 사유");
    expect(processSettlement("st-3", "HOLD", "op", "계좌 확인 중")).toMatchObject({ status: "HELD", holdReason: "계좌 확인 중" });
    const released = processSettlement("st-3", "RELEASE", "op");
    expect(released.holdReason).toBeNull();
    expect(released.events.map((e) => e.action)).toEqual(["CLOSE", "HOLD", "RELEASE"]);
  });

  it("송금 파일에 담은 정산은 다시 담을 수 없고, 이체 중에서만 지급 완료가 된다", () => {
    const all = () => true;
    expect(() => markPaid(["st-2"])).toThrow("이체 중");
    expect(() => startTransfer(["st-2", "st-1"], all)).toThrow("지급 대상");
    expect(startTransfer(["st-2", "st-3"], all)).toMatchObject({ count: 2 });
    expect(() => startTransfer(["st-2"], all)).toThrow("지급 대상");
    processSettlement("st-3", "CANCEL_TRANSFER");
    expect(markPaid(["st-2"])).toEqual({ count: 1 });
    expect(() => processSettlement("st-2", "CANCEL_TRANSFER")).toThrow("이미");
  });
});
