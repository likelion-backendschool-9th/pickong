package com.pickong.creator.domain;

import lombok.Getter;

/** 크리에이터 업무 규칙 위반. 전송 계층에서 필요한 응답 계약에 매핑합니다. */
@Getter
public final class CreatorDomainException extends RuntimeException {

    public enum Reason {
        INVALID_INPUT,
        INVALID_CATEGORY,
        INVALID_CHANNEL_URL,
        INVALID_REVIEW,
        INVALID_REJECTION_REASON,
        REJECTION_REASON_TOO_LONG,
        ALREADY_REVIEWED,
        REDACTED_APPLICATION,
        INVALID_APPROVAL_SOURCE,
        INVALID_FEE_RATE,
        INVALID_SNAPSHOT
    }

    private final Reason reason;

    public CreatorDomainException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }
}
