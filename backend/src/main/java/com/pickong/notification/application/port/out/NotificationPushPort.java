package com.pickong.notification.application.port.out;

/** 받는 사람에게 실시간으로 알림 소식을 보냅니다. 실패해도 예외를 던지지 않습니다 (원본은 DB) */
public interface NotificationPushPort {

    /** 새 알림이 생김. 현재 트랜잭션이 커밋된 뒤에 보냅니다 */
    void pushCreated(long userId);
}
