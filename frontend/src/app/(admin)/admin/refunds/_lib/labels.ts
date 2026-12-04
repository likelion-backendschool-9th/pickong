import type { RefundRequest } from "../../_api/adminApi";

export const REASON: Record<string, string> = {
  WRONG_PURCHASE: "실수로 잘못 구매",
  NOT_AS_DESCRIBED: "소개와 내용이 다름",
  CLOSED_PLACES: "폐업한 장소가 많음",
  DUPLICATE: "중복 결제",
  ETC: "기타",
};

export const BLOCK_LABEL: Record<NonNullable<RefundRequest["blockedReason"]>, string> = {
  VIEWED: "이미 열람한 구매",
  EXPIRED: "구매 7일 뒤에 신청",
  SETTLED: "정산에 포함된 구매",
};
