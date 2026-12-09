import { describe, expect, it } from "vitest";
import { db, ME_ID } from "../db.ts";
import { accrual, closeMonth, closeSellerMonth, processSettlement } from "./settlementLedger.ts";

describe("월 정산 mock", () => {
  it("최소 금액을 넘긴 크리에이터만 정산을 만들고 같은 판매는 다시 담지 않는다", () => {
    expect(accrual("u-jimin").eligible).toBe(false);
    const before = accrual(ME_ID);
    const created = closeMonth([ME_ID, "u-jimin"]);
    expect(created.map((r) => [r.userId, r.preTaxAmount])).toEqual([[ME_ID, before.share]]);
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

  it("수동 마감은 시작하지 않은 월과 형식 오류를 거절하고, 대상 판매가 없으면 빈 응답을 준다", () => {
    const now = Date.parse("2027-01-01T00:00:00+09:00");
    expect(() => closeSellerMonth("u-no-sales", "2027-01", "admin", now)).toThrow("아직 마감");
    expect(() => closeSellerMonth("u-no-sales", "2026-13", "admin", now)).toThrow("대상 월");
    expect(closeSellerMonth("u-no-sales", "2026-12", "admin", now)).toBeUndefined();
  });

  it("보류는 사유가 있어야 하고 처리할 때마다 기록이 남는다", () => {
    expect(() => processSettlement("st-3", "HOLD", "op", " ")).toThrow("보류 사유");
    expect(processSettlement("st-3", "HOLD", "op", "계좌 확인 중")).toMatchObject({ status: "HELD", holdReason: "계좌 확인 중" });
    const released = processSettlement("st-3", "RELEASE", "op");
    expect(released.holdReason).toBeNull();
    expect(released.events.map((e) => e.action)).toEqual(["CLOSE", "HOLD", "RELEASE"]);
  });

  it("이미 보류한 정산과 지급 완료된 정산에는 같은 작업을 적용할 수 없다", () => {
    expect(() => processSettlement("st-1", "HOLD", "op", "지급 검토")).toThrow("이미");
    processSettlement("st-2", "HOLD", "op", "계좌 확인 중");
    expect(() => processSettlement("st-2", "HOLD", "op", "다시 보류")).toThrow("이미");
    expect(processSettlement("st-2", "RELEASE", "op").status).toBe("PENDING");
  });
});
