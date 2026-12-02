package com.pickong.notification.domain;

import com.pickong.common.error.ErrorCode;
import lombok.Getter;

/** 알림 모듈 오류 코드. */
@Getter
public enum NotificationErrorCode implements ErrorCode {

    /** 없는 알림이거나 내 알림이 아님 (남의 알림은 있다는 것도 알리지 않음) */
    NOTIFICATION_NOT_FOUND(404, "알림을 찾을 수 없어요.");

    private final int status;
    private final String message;

    NotificationErrorCode(int status, String message) {
        this.status = status;
        this.message = message;
    }
}
