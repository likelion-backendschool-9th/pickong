package com.pickong.plan.application.port.out;

import com.pickong.plan.domain.model.Plan;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 일정 쓰기 저장소. plans · plan_items만 다룹니다. */
public interface PlanPersistencePort {

    /** 새 일정과 장소를 저장하고, id가 채워진 일정을 돌려줍니다. */
    Plan create(Plan plan);

    /** 일정을 행 잠금과 함께 읽습니다. 고치기 · 삭제 · 방문 기록이 서로 덮어쓰지 않게 */
    Optional<Plan> findForUpdate(UUID publicId);

    /** 바뀐 값과 장소 목록(넣기 · 빼기 · 순서 · 방문 여부)을 반영합니다. */
    void update(Plan plan);

    /** 일정과 장소를 지웁니다. */
    void delete(long planId);

    /** 회원의 일정과 장소를 모두 지웁니다. */
    void deleteAllOf(long userId);

    /** 이 장소(내부 id)가 들어 있는 일정의 공개 id, 일정 id 순서 (#508) */
    List<UUID> findPlanIdsWithPlace(long placeId);
}
