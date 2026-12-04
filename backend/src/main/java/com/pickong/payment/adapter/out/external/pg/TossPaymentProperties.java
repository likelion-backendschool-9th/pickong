package com.pickong.payment.adapter.out.external.pg;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 토스페이먼츠 API 개별 연동 키. 값은 backend/.env 또는 배포 환경변수로만 넣습니다.
 *
 * @param secretKey          TOSS_SECRET_KEY. test_sk 또는 운영 프로필의 live_sk
 * @param webhookSecurityKey TOSS_WEBHOOK_SECURITY_KEY. 이 단계의 승인·조회·취소에서는 쓰지 않습니다.
 * @param baseUrl            API 주소
 */
@ConfigurationProperties("pickong.payment.toss")
public record TossPaymentProperties(String secretKey, String webhookSecurityKey, String baseUrl) {

    public TossPaymentProperties {
        secretKey = secretKey == null ? "" : secretKey.strip();
        webhookSecurityKey = webhookSecurityKey == null ? "" : webhookSecurityKey.strip();
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://api.tosspayments.com" : baseUrl.strip();
    }

    public boolean hasSecretKey() {
        return !secretKey.isEmpty();
    }
}
