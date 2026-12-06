import { describe, expect, it } from "vitest";
import { refundBlock } from "./refundRules.ts";

const base = { viewedAt: null, requestedAt: "2026-12-05T00:00:00Z", deadline: "2026-12-07T00:00:00Z", settlementId: null };

describe("환불 승인 판정", () => {
  it("열람 전, 기한 내 신청, 정산 전이면 승인할 수 있다", () => {
    expect(refundBlock(base)).toBeNull();
    expect(refundBlock({ ...base, requestedAt: base.deadline })).toBe("EXPIRED");
  });

  it("열람, 기한 지난 신청, 정산 포함은 막는다", () => {
    expect(refundBlock({ ...base, viewedAt: "2026-12-04T00:00:00Z" })).toBe("VIEWED");
    expect(refundBlock({ ...base, requestedAt: "2026-12-07T00:00:01Z" })).toBe("EXPIRED");
    expect(refundBlock({ ...base, settlementId: "st-1", viewedAt: "x" })).toBe("SETTLED");
  });
});
