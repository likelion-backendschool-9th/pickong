package com.pickong.payment.domain.vo;

/**
 * 환불 상태.
 */
public enum RefundStatus {
    REQUESTED,
    PROCESSING,
    CANCEL_UNKNOWN,
    REJECTED,
    COMPLETED;

    public boolean blocksOpening() {
        return this == REQUESTED || inProgress();
    }

    public boolean inProgress() {
        return this == PROCESSING || this == CANCEL_UNKNOWN;
    }
}
