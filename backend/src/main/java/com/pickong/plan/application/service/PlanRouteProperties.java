package com.pickong.plan.application.service;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 동선 추천 설정 (pickong.plan.route.*).
 *
 * @param walkingDailyLimit 회원이 하루(한국 시간)에 카카오 도보 경로를 새로 부를 수 있는 동선 추천 수 (기본 5, #416)
 */
@ConfigurationProperties("pickong.plan.route")
public record PlanRouteProperties(Integer walkingDailyLimit) {

    public PlanRouteProperties {
        walkingDailyLimit = walkingDailyLimit == null || walkingDailyLimit < 0 ? 5 : walkingDailyLimit;
    }
}
