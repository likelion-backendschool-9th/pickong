package com.pickong.monitoring.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Refresh Token 재사용 집계 설정 (pickong.monitoring.refresh-reuse.*, #540).
 *
 * @param retention 일별 집계를 남기는 기간(기본 90일). 지난 날의 행은 매일 정리 작업이 지웁니다
 */
@ConfigurationProperties("pickong.monitoring.refresh-reuse")
public record RefreshReuseProperties(Duration retention) {

    public RefreshReuseProperties {
        if (retention == null) {
            retention = Duration.ofDays(90);
        }
    }
}
