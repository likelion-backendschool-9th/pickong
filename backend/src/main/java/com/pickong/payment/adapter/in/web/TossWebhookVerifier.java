package com.pickong.payment.adapter.in.web;

import com.pickong.payment.adapter.out.external.pg.TossPaymentProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * 토스페이먼츠 웹훅 서명. {@code {원문 본문}:{tosspayments-webhook-transmission-time}} 을 보안 키로 HMAC-SHA256 합니다.
 * 비교 값과 키는 예외에 넣지 않습니다.
 */
@Component
public class TossWebhookVerifier {
    static final Duration MAX_SKEW = Duration.ofMinutes(5);
    private static final String HMAC = "HmacSHA256";

    private final TossPaymentProperties properties;
    private final Clock clock;

    public TossWebhookVerifier(TossPaymentProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public boolean verify(byte[] rawBody, String transmissionTime, String signatureHeader) {
        if (properties.webhookSecurityKey() == null || properties.webhookSecurityKey().isBlank()
                || rawBody == null || transmissionTime == null || transmissionTime.isBlank()
                || signatureHeader == null || signatureHeader.isBlank() || !fresh(transmissionTime)) {
            return false;
        }
        byte[] expected = hmac(rawBody, transmissionTime);
        if (expected == null) {
            return false;
        }
        for (String part : signatureHeader.split(",")) {
            String token = part.trim();
            if (!token.startsWith("v1:")) {
                continue;
            }
            try {
                byte[] presented = Base64.getDecoder().decode(token.substring(3));
                if (MessageDigest.isEqual(expected, presented)) {
                    return true;
                }
            } catch (IllegalArgumentException exception) {
                // 서명이 base64가 아니면 다음 서명을 봅니다.
            }
        }
        return false;
    }

    private boolean fresh(String transmissionTime) {
        try {
            OffsetDateTime sent = OffsetDateTime.parse(transmissionTime);
            Duration skew = Duration.between(sent.toInstant(), clock.instant()).abs();
            return skew.compareTo(MAX_SKEW) <= 0;
        } catch (DateTimeParseException exception) {
            return false;
        }
    }

    private byte[] hmac(byte[] rawBody, String transmissionTime) {
        try {
            Mac mac = Mac.getInstance(HMAC);
            mac.init(new SecretKeySpec(properties.webhookSecurityKey().getBytes(StandardCharsets.UTF_8), HMAC));
            mac.update(rawBody);
            mac.update((byte) ':');
            mac.update(transmissionTime.getBytes(StandardCharsets.UTF_8));
            return mac.doFinal();
        } catch (Exception exception) {
            return null;
        }
    }
}
