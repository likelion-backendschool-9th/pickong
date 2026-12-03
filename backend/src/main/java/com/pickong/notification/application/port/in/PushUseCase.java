package com.pickong.notification.application.port.in;

import com.pickong.notification.application.dto.NewMessagePush;

/**
 * 푸시 발송 (common 5.20). 커밋 뒤 별도 스레드의 리스너에서 부르며, 보낼지 정하고(회원 상태 · 알림 설정 · 기기별 설정 ·
 * 보이는 알림) FCM으로 보냅니다. 실패해도 예외를 던지지 않고, 다시 보내지 않습니다.
 */
public interface PushUseCase {

    /** 새로 저장된 앱 안 알림을 받는 사람의 기기로 */
    void pushNotification(long recipientId, long notificationId);

    /** 새 메시지를 받는 사람들의 기기로 */
    void pushMessage(NewMessagePush message);
}
