package com.pickong.payment.adapter.out.external.pg;

/** 토스 Payment.status를 내부 처리 방향으로 바꿉니다. 구매 권한은 여기서 만들지 않습니다. */
public enum TossPaymentDecision {
    CONFIRMABLE,
    FAILED,
    APPROVING,
    CANCELED,
    UNKNOWN;

    public static TossPaymentDecision of(String tossStatus) {
        if (tossStatus == null) {
            return UNKNOWN;
        }
        return switch (tossStatus) {
            case "DONE" -> CONFIRMABLE;
            case "ABORTED", "EXPIRED" -> FAILED;
            case "READY", "IN_PROGRESS" -> APPROVING;
            case "CANCELED" -> CANCELED;
            default -> UNKNOWN;
        };
    }
}
