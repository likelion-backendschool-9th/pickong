package com.pickong.notification.application.service;

import com.pickong.notification.application.dto.NewMessagePush;
import com.pickong.notification.application.dto.NotificationResult;
import com.pickong.notification.application.dto.NotificationType;
import com.pickong.notification.application.dto.PushMessage;
import com.pickong.notification.application.dto.PushTarget;
import com.pickong.notification.application.port.in.PushUseCase;
import com.pickong.notification.application.port.out.DevicePersistencePort;
import com.pickong.notification.application.port.out.NotificationQueryPort;
import com.pickong.notification.application.port.out.PushSenderPort;
import com.pickong.notification.application.port.out.PushTargetQueryPort;
import com.pickong.user.application.dto.NotificationSettings;
import com.pickong.user.application.port.in.UserSettingsUseCase;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 보낼지 정하고 보냅니다 (common 5.21 '보내는 조건').
 * <p>
 * 트랜잭션을 두지 않습니다. FCM 호출 동안 DB 연결을 잡고 있지 않으려고 읽기 · 보내기 · 무효 기기 지우기를 각각 따로 합니다.
 * 기기가 없는 회원이 대부분이라 기기부터 찾고, 없으면 설정 · 알림을 읽지 않습니다.
 */
@Service
public class PushService implements PushUseCase {

    private static final Logger log = LoggerFactory.getLogger(PushService.class);

    private final PushTargetQueryPort targets;
    private final NotificationQueryPort notifications;
    private final UserSettingsUseCase settings;
    private final PushSenderPort sender;
    private final DevicePersistencePort devices;

    public PushService(PushTargetQueryPort targets, NotificationQueryPort notifications, UserSettingsUseCase settings,
                       PushSenderPort sender, DevicePersistencePort devices) {
        this.targets = targets;
        this.notifications = notifications;
        this.settings = settings;
        this.sender = sender;
        this.devices = devices;
    }

    @Override
    public void pushNotification(long recipientId, long notificationId) {
        try {
            List<PushTarget> to = targets.findTargets(List.of(recipientId));
            if (to.isEmpty()) {
                return;
            }
            Optional<NotificationResult> visible = notifications.findVisibleOne(recipientId, notificationId);
            if (visible.isEmpty() || !allows(settings.getNotificationSettings(recipientId), visible.get().type())) {
                return;
            }
            send(to, PushTexts.of(visible.get()));
        } catch (RuntimeException e) {
            log.warn("알림 {} 푸시 실패", notificationId, e);
        }
    }

    @Override
    public void pushMessage(NewMessagePush message) {
        try {
            if (message.recipientIds().isEmpty()) {
                return;
            }
            Map<Long, Boolean> allowed = new HashMap<>();
            List<PushTarget> to = targets.findTargets(message.recipientIds()).stream()
                    .filter(t -> allowed.computeIfAbsent(t.userId(),
                            userId -> allowsMessage(settings.getNotificationSettings(userId))))
                    .toList();
            if (!to.isEmpty()) {
                send(to, PushTexts.of(message));
            }
        } catch (RuntimeException e) {
            log.warn("대화방 {} 메시지 푸시 실패", message.conversationId(), e);
        }
    }

    private void send(List<PushTarget> to, PushMessage message) {
        List<Long> invalid = sender.send(to, message);
        if (!invalid.isEmpty()) {
            devices.deleteByIds(invalid);
        }
    }

    static boolean allows(NotificationSettings s, NotificationType type) {
        if (!s.pushEnabled()) {
            return false;
        }
        return switch (type) {
            case FOLLOW -> s.follow();
            case FEED_LIKE, COMMENT_LIKE -> s.like();
            case COMMENT, COMMENT_REPLY -> s.comment();
            case PLAN_REMINDER -> s.planReminder();
        };
    }

    static boolean allowsMessage(NotificationSettings s) {
        return s.pushEnabled() && s.message();
    }
}
