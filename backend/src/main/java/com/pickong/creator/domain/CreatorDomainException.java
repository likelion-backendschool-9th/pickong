package com.pickong.creator.domain;

import lombok.Getter;

/** 저장된 크리에이터 데이터가 불변식을 깨뜨린 경우. 사용자 입력 오류로 바꾸지 않습니다. */
@Getter
public final class CreatorDomainException extends RuntimeException {

    public enum Reason {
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
