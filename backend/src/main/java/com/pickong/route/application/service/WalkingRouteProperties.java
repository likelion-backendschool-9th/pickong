package com.pickong.route.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 도보 길찾기 호출 제한 (pickong.route.walking.*).
 *
 * @param maxCallsPerRequest 이동 시간 표 · 구간 계산 한 번에 외부 API를 부르는 최대 횟수(캐시에 없는 쌍만 셈). 넘는 쌍은 어림값 (기본 60)
 * @param concurrency        동시에 부르는 수 (기본 6)
 * @param timeout            계산 한 번에 외부 호출을 기다리는 최대 시간. 못 받은 쌍은 어림값 (기본 8초)
 */
@ConfigurationProperties("pickong.route.walking")
public record WalkingRouteProperties(Integer maxCallsPerRequest, Integer concurrency, Duration timeout) {

    public WalkingRouteProperties {
        maxCallsPerRequest = maxCallsPerRequest == null || maxCallsPerRequest < 0 ? 60 : maxCallsPerRequest;
        concurrency = concurrency == null || concurrency < 1 ? 6 : concurrency;
        timeout = timeout == null ? Duration.ofSeconds(8) : timeout;
    }
}
