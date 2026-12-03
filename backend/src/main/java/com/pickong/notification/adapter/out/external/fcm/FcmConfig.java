package com.pickong.notification.adapter.out.external.fcm;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import com.pickong.notification.application.port.out.PushSenderPort;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 푸시 발송기 고르기. {@code pickong.push.fcm.credentials}(FIREBASE_CREDENTIALS)가 있으면 FCM, 없으면 로그만 남기는 발송기입니다
 * (Redis가 없을 때 서버 안 전달을 쓰는 UserPushRelayConfig와 같은 방식).
 * 값이 있는데 키로 읽을 수 없으면 잘못된 설정이라 앱을 시작하지 않습니다.
 */
@Configuration
class FcmConfig {

    private static final Logger log = LoggerFactory.getLogger(FcmConfig.class);

    /** 테스트처럼 한 JVM에서 컨텍스트를 여러 번 만들어도 같은 이름의 앱을 다시 쓰도록 이름을 둡니다 */
    static final String APP_NAME = "pickong-push";

    @Bean
    PushSenderPort pushSender(@Value("${pickong.push.fcm.credentials:}") String credentials,
                              @Value("${pickong.frontend.base-url}") String frontendBaseUrl) {
        if (credentials == null || credentials.isBlank()) {
            log.info("FIREBASE_CREDENTIALS가 없어 푸시를 보내지 않습니다 (기기 등록은 동작)");
            return new LoggingPushSender();
        }
        return new FcmPushSender(FirebaseMessaging.getInstance(app(credentials)), frontendBaseUrl);
    }

    private static FirebaseApp app(String credentials) {
        for (FirebaseApp existing : FirebaseApp.getApps()) {
            if (existing.getName().equals(APP_NAME)) {
                return existing;
            }
        }
        try {
            GoogleCredentials google = GoogleCredentials.fromStream(new ByteArrayInputStream(json(credentials)));
            return FirebaseApp.initializeApp(FirebaseOptions.builder().setCredentials(google).build(), APP_NAME);
        } catch (IOException | IllegalArgumentException e) {
            throw new IllegalStateException("FIREBASE_CREDENTIALS를 서비스 계정 키로 읽을 수 없습니다 (JSON 원문 또는 base64)", e);
        }
    }

    /** JSON 원문이면 그대로, 아니면 base64로 보고 풉니다 (환경변수에 줄바꿈 있는 JSON을 넣기 어려울 때) */
    static byte[] json(String credentials) {
        String value = credentials.strip();
        if (value.startsWith("{")) {
            return value.getBytes(StandardCharsets.UTF_8);
        }
        return Base64.getMimeDecoder().decode(value);
    }
}
