package com.pickong.plan.application.port.out;

import com.pickong.plan.application.dto.SavedRouteLeg;
import java.time.OffsetDateTime;
import java.util.List;

/** 일정에 저장한 실제 도보 구간 (#418, plan_route_legs) */
public interface PlanRouteLegPort {

    /**
     * 저장한 순서에 맞춥니다: 이어지는 쌍(consecutive, 순서대로 항목 id)이 아니거나 만료된 구간은 지우고,
     * walked(새로 받아 둔 실제 도보 구간)는 expiresAt까지로 넣거나 바꿉니다. 나머지 이어지는 쌍의 기존 구간은 그대로 둡니다.
     */
    void sync(long planId, List<Long> consecutive, List<SavedRouteLeg> walked, OffsetDateTime expiresAt, OffsetDateTime now);

    /** 만료된 구간을 모두 지우고 지운 수를 돌려줍니다 (매일 정리 작업) */
    int deleteExpired(OffsetDateTime now);
}
