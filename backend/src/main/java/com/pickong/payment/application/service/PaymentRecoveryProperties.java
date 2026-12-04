package com.pickong.payment.application.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** APPROVING 조회 주기. 한 번에 가져오는 주문 수를 제한합니다. */
@ConfigurationProperties("pickong.payment.recovery")
public record PaymentRecoveryProperties(long intervalMs, long initialDelayMs, long minAgeSeconds, int batchSize) {

    public PaymentRecoveryProperties {
        intervalMs = intervalMs <= 0 ? 60_000 : intervalMs;
        initialDelayMs = initialDelayMs <= 0 ? 60_000 : initialDelayMs;
        minAgeSeconds = minAgeSeconds < 0 ? 60 : minAgeSeconds;
        batchSize = batchSize <= 0 ? 20 : Math.min(batchSize, 100);
    }
}
