const REVIEW_ROLES = new Set(["SUPER_ADMIN", "OPERATOR"]);

/** 버튼을 보여줄 조건. 요청이 진행 중이어도 버튼은 남기고 비활성화합니다. */
export function canShowCreatorReviewActions(
  role: string | null | undefined,
  application: { status: string; reviewable: boolean },
) {
  return !!role && REVIEW_ROLES.has(role) && application.status === "PENDING" && application.reviewable;
}

/** 심사 요청을 보낼 수 있는 조건. 역할이 없거나 요청 중이면 요청을 만들지 않습니다. */
export function canSubmitCreatorReview(
  role: string | null | undefined,
  application: { status: string; reviewable: boolean },
  requestPending: boolean,
) {
  return canShowCreatorReviewActions(role, application) && !requestPending;
}
