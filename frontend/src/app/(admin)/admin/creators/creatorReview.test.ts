import { describe, expect, it } from "vitest";
import { claimSubmit } from "@/shared/lib/claimSubmit";
import { canShowCreatorReviewActions, canSubmitCreatorReview } from "./creatorReview";

const pending = { status: "PENDING", reviewable: true };
const blocked = { status: "PENDING", reviewable: false };
const reviewed = { status: "APPROVED", reviewable: false };

describe("크리에이터 심사 권한", () => {
  it("활성 SUPER_ADMIN과 OPERATOR만 심사 가능한 대기 신청을 처리한다", () => {
    for (const role of ["SUPER_ADMIN", "OPERATOR"]) {
      expect(canShowCreatorReviewActions(role, pending)).toBe(true);
      expect(canSubmitCreatorReview(role, pending, false)).toBe(true);
      expect(canSubmitCreatorReview(role, blocked, false)).toBe(false);
      expect(canSubmitCreatorReview(role, reviewed, false)).toBe(false);
    }
  });

  it("CS·알 수 없는 역할·역할 없음·진행 중에는 요청을 만들지 않는다", () => {
    for (const role of ["CS", "AUDITOR", null, undefined]) {
      expect(canShowCreatorReviewActions(role, pending)).toBe(false);
      expect(canSubmitCreatorReview(role, pending, false)).toBe(false);
    }
    expect(canShowCreatorReviewActions("OPERATOR", pending)).toBe(true);
    expect(canSubmitCreatorReview("OPERATOR", pending, true)).toBe(false);
  });

  it("같은 차례의 두 번째 클릭은 요청을 만들지 않는다", () => {
    const inFlight = { current: false };
    expect(claimSubmit(inFlight, true)).toBe(true);
    expect(claimSubmit(inFlight, true)).toBe(false);
    expect(inFlight.current).toBe(true);
    inFlight.current = false;
    expect(claimSubmit(inFlight, false)).toBe(false);
    expect(inFlight.current).toBe(false);
  });
});
