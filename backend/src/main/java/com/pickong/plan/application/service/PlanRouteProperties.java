package com.pickong.plan.application.service;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 동선 추천 설정 (pickong.plan.route.*).
 *
 * @param walkingDailyLimit 회원이 하루(한국 시간)에 카카오 도보 경로를 새로 부를 수 있는 동선 추천 수 (기본 5, #416)
 * @param savedLegTtl       순서를 저장할 때 일정에 남기는 실제 도보 구간의 기한. 카카오 운영정책상 최신으로 유지해야 해서 (기본 7일, #418)
 */
@ConfigurationProperties("pickong.plan.route")
public record PlanRouteProperties(Integer walkingDailyLimit, Duration savedLegTtl) {

    public PlanRouteProperties {
        walkingDailyLimit = walkingDailyLimit == null || walkingDailyLimit < 0 ? 5 : walkingDailyLimit;
        savedLegTtl = savedLegTtl == null ? Duration.ofDays(7) : savedLegTtl;
    }
}
