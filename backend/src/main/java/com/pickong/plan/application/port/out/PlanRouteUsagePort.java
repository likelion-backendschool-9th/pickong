package com.pickong.plan.application.port.out;

import java.time.OffsetDateTime;

/** 동선 추천의 도보 경로 호출 이력 (#416). 회원별 하루 제한을 셉니다. */
public interface PlanRouteUsagePort {

    /**
     * 회원 잠금을 잡고 since 이후 이력이 limit보다 적으면 now로 하나 남기고 true. 다 썼으면 남기지 않고 false.
     * 동시에 여러 번 불려도 limit을 넘지 않습니다. since 이전 이력은 이때 지웁니다.
     */
    boolean tryUse(long userId, OffsetDateTime since, OffsetDateTime now, int limit);

    /** tryUse가 usedAt으로 남긴 이력 하나를 되돌립니다. 카카오 호출이 모두 실패해 실제 도보를 하나도 받지 못한 경우 */
    void cancel(long userId, OffsetDateTime usedAt);

    /** 회원의 이력을 모두 지웁니다 (탈퇴 익명화) */
    void deleteAllOf(long userId);
}
