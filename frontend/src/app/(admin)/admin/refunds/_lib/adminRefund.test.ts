import { describe, expect, it } from "vitest";
import type { RefundRequest } from "../../_api/adminApi";
import { refundReviewable, refundStatusLabel } from "./labels";

describe("관리자 환불 진행 상태", () => {
  it.each([
    ["REQUESTED", "대기", true],
    ["PROCESSING", "결제 취소 처리 중", false],
    ["CANCEL_UNKNOWN", "결제 취소 결과 확인 중", false],
  ] as const)("202에 대응하는 %s 상태의 표시와 처리 버튼을 구분한다", (processingStatus, label, reviewable) => {
    const refund = { status: "REFUND_REQUESTED", processingStatus } as const;
    expect(refundStatusLabel(refund as RefundRequest)).toBe(label);
    expect(refundReviewable(refund as RefundRequest)).toBe(reviewable);
  });
});
