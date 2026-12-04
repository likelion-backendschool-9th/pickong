package com.pickong.route.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 도보 길찾기 호출 · 캐시 설정 (pickong.route.walking.*). 값은 모두 application.yml에 적어 둡니다.
 *
 * @param maxCallsPerRequest 동선 추천 한 번에 외부 API를 부르는 최대 횟수(캐시에 없는 쌍만 셈). 넘는 쌍은 어림값 (기본 60)
 * @param concurrency        동시에 부르는 수 (기본 6)
 * @param timeout            계산 한 번에 외부 호출을 기다리는 최대 시간. 못 받은 쌍은 어림값 (기본 8초)
 * @param cache              결과 캐시
 */
@ConfigurationProperties("pickong.route.walking")
public record WalkingRouteProperties(Integer maxCallsPerRequest, Integer concurrency, Duration timeout, Cache cache) {

    public WalkingRouteProperties {
        maxCallsPerRequest = maxCallsPerRequest == null || maxCallsPerRequest < 0 ? 60 : maxCallsPerRequest;
        concurrency = concurrency == null || concurrency < 1 ? 6 : concurrency;
        timeout = timeout == null ? Duration.ofSeconds(8) : timeout;
        cache = cache == null ? new Cache(null, null, null) : cache;
    }

    /**
     * @param ttl        찾은 길을 두는 기간. 카카오 운영정책상 최신으로 유지해야 해서 짧게 (기본 하루)
     * @param noRouteTtl 길이 없다는 답을 두는 기간 (기본 1시간)
     * @param maxEntries 최대 칸 수. 넘으면 오래 안 쓴 것부터 지움. 구간 하나가 좌표 20점 안팎이라 칸당 수 KB (기본 5,000)
     */
    public record Cache(Duration ttl, Duration noRouteTtl, Integer maxEntries) {

        public Cache {
            ttl = ttl == null ? Duration.ofHours(24) : ttl;
            noRouteTtl = noRouteTtl == null ? Duration.ofHours(1) : noRouteTtl;
            maxEntries = maxEntries == null || maxEntries < 1 ? 5000 : maxEntries;
        }
    }
}
