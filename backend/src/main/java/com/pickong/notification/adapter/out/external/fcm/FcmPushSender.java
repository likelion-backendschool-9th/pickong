package com.pickong.notification.adapter.out.external.fcm;

import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.Notification;
import com.google.firebase.messaging.SendResponse;
import com.google.firebase.messaging.WebpushConfig;
import com.google.firebase.messaging.WebpushFcmOptions;
import com.google.firebase.messaging.WebpushNotification;
import com.pickong.notification.application.dto.PushMessage;
import com.pickong.notification.application.dto.PushTarget;
import com.pickong.notification.application.port.out.PushSenderPort;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FCM HTTP v1으로 보냅니다 (firebase-admin {@code sendEach}, 한 번에 500개까지).
 * <p>
 * 모든 플랫폼에 같은 {@code notification { title, body }} + {@code data { type, link }}를 보내고, 웹만 따로
 * 같은 대화방 알림 겹치기(tag)와 누르면 열 주소(fcm_options.link)를 넣습니다. iOS · Android 앱이 생기면 여기에 apns · android
 * 설정만 더하면 됩니다.
 */
class FcmPushSender implements PushSenderPort {

    private static final Logger log = LoggerFactory.getLogger(FcmPushSender.class);

    /** sendEach 한 번에 넣을 수 있는 최대 메시지 수 */
    static final int BATCH = 500;

    /**
     * 기기를 지울 오류: 앱 삭제 · 토큰 만료(UNREGISTERED), 다른 Firebase 프로젝트의 토큰(SENDER_ID_MISMATCH).
     * INVALID_ARGUMENT는 토큰이 아니라 메시지 내용이 잘못됐을 수도 있어 지우지 않고 로그만 남깁니다.
     */
    private static final Set<MessagingErrorCode> GONE = Set.of(MessagingErrorCode.UNREGISTERED,
            MessagingErrorCode.SENDER_ID_MISMATCH);

    private final FirebaseMessaging messaging;
    private final String frontendBaseUrl;

    FcmPushSender(FirebaseMessaging messaging, String frontendBaseUrl) {
        this.messaging = messaging;
        this.frontendBaseUrl = frontendBaseUrl.endsWith("/")
                ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1) : frontendBaseUrl;
    }

    @Override
    public List<Long> send(List<PushTarget> targets, PushMessage message) {
        List<Long> gone = new ArrayList<>();
        for (int from = 0; from < targets.size(); from += BATCH) {
            List<PushTarget> chunk = targets.subList(from, Math.min(from + BATCH, targets.size()));
            List<Message> messages = chunk.stream().map(t -> toMessage(t.token(), message)).toList();
            BatchResponse response;
            try {
                response = messaging.sendEach(messages);
            } catch (FirebaseMessagingException e) {
                log.warn("푸시 발송 실패 ({}개 기기): {}", chunk.size(), e.getMessagingErrorCode(), e);
                continue;
            }
            List<SendResponse> results = response.getResponses();
            for (int i = 0; i < results.size(); i++) {
                SendResponse result = results.get(i);
                if (result.isSuccessful()) {
                    continue;
                }
                MessagingErrorCode code = result.getException() == null ? null
                        : result.getException().getMessagingErrorCode();
                if (code != null && GONE.contains(code)) {
                    gone.add(chunk.get(i).deviceId());
                } else {
                    log.warn("기기 {} 푸시 실패: {}", chunk.get(i).deviceId(), code, result.getException());
                }
            }
        }
        return gone;
    }

    Message toMessage(String token, PushMessage m) {
        WebpushConfig.Builder web = WebpushConfig.builder();
        if (m.tag() != null) {
            // title · body는 위 notification 값을 그대로 쓰고 tag만 더함 (같은 tag는 브라우저에서 하나로 겹침)
            web.setNotification(WebpushNotification.builder().setTitle(m.title()).setBody(m.body()).setTag(m.tag())
                    .build());
        }
        // FCM은 https 주소만 받습니다. 로컬(http://localhost)에서는 넣지 않고 서비스 워커가 data.link로 엽니다.
        if (frontendBaseUrl.startsWith("https://")) {
            web.setFcmOptions(WebpushFcmOptions.withLink(frontendBaseUrl + m.link()));
        }
        return Message.builder()
                .setToken(token)
                .setNotification(Notification.builder().setTitle(m.title()).setBody(m.body()).build())
                .putData("type", m.type())
                .putData("link", m.link())
                .setWebpushConfig(web.build())
                .build();
    }
}
