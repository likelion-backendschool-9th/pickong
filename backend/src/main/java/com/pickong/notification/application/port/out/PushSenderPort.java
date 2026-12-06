package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.PushMessage;
import com.pickong.notification.application.dto.PushTarget;
import java.util.List;

/** 푸시 발송 (FCM). 보내는 데 실패해도 예외를 던지지 않습니다. */
public interface PushSenderPort {

    /** @return 토큰이 더는 유효하지 않다고 답한 기기의 id (지울 기기) */
    List<Long> send(List<PushTarget> targets, PushMessage message);
}
