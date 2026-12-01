package com.pickong.creator.application;

import com.pickong.common.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CreatorErrorCode implements ErrorCode {
    CREATOR_APPLICATION_NOT_FOUND(404, "크리에이터 신청을 찾을 수 없어요."),
    CREATOR_APPLICATION_NOT_ALLOWED(409, "현재 계정 상태에서는 신청할 수 없어요."),
    ALREADY_PENDING(409, "이미 심사 중인 신청이 있어요."),
    ALREADY_CREATOR(409, "이미 크리에이터 자격이 있어요."),
    CREATOR_APPLICATION_NOT_REVIEWABLE(409, "현재 이 신청을 심사할 수 없어요."),
    ALREADY_REVIEWED(409, "이미 심사한 신청이에요.");

    private final int status;
    private final String message;
}
