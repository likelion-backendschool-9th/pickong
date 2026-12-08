package com.pickong.auth.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Refresh Token 설정 (pickong.auth.refresh-token.*).
 *
 * @param ttl              수명. 재발급할 때마다 '지금 + ttl'로 연장됩니다(기본 7일)
 * @param cleanupRetention 만료된 뒤 이만큼 지난 토큰 행을 정리 작업이 지웁니다(기본 7일).
 *                         만료 전에는 지우지 않으므로, 폐기된 토큰의 재사용 감지는 만료될 때까지 그대로 동작합니다
 * @param reuseGrace       폐기된 지 이 시간이 안 지난 토큰이 다시 오면 탈취가 아니라 재발급 응답을 못 받은 재시도로 봅니다(기본 30초).
 *                         모바일에서 응답이 반영되기 전에 연결이 끊겨 옛 토큰이 다시 오는 경우를 위해서입니다(#515)
 * @param absoluteTtl      세션(family) 최대 수명. 첫 로그인부터 이만큼 지나면 계속 접속해도 재발급을 거절하고 다시 로그인하게 합니다(기본 30일, #553).
 *                         탈취된 토큰을 계속 재발급해 세션을 끝없이 늘리지 못하게 합니다
 */
@ConfigurationProperties("pickong.auth.refresh-token")
public record RefreshTokenProperties(Duration ttl, Duration cleanupRetention, Duration reuseGrace, Duration absoluteTtl) {

    public RefreshTokenProperties {
        if (ttl == null) {
            ttl = Duration.ofDays(7);
        }
        if (cleanupRetention == null) {
            cleanupRetention = Duration.ofDays(7);
        }
        if (reuseGrace == null) {
            reuseGrace = Duration.ofSeconds(30);
        }
        if (absoluteTtl == null) {
            absoluteTtl = Duration.ofDays(30);
        }
    }
}
