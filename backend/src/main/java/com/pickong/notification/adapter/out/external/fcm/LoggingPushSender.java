package com.pickong.notification.adapter.out.external.fcm;

import com.pickong.notification.application.dto.PushMessage;
import com.pickong.notification.application.dto.PushTarget;
import com.pickong.notification.application.port.out.PushSenderPort;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Firebase 키가 없을 때(로컬 · 테스트): 보내지 않고 로그만 남깁니다. 기기 등록 API는 그대로 동작합니다. */
class LoggingPushSender implements PushSenderPort {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushSender.class);

    @Override
    public List<Long> send(List<PushTarget> targets, PushMessage message) {
        log.info("FIREBASE_CREDENTIALS가 없어 푸시를 보내지 않음 ({}개 기기): {} - {}", targets.size(), message.title(),
                message.body());
        return List.of();
    }
}
