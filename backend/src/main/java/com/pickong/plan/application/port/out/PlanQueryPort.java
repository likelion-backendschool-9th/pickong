package com.pickong.plan.application.port.out;

import com.pickong.plan.application.dto.PlanResult;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 일정 화면 조회. 장소 표시 정보를 places에서 함께 읽습니다.
 * 삭제됐거나 이제 볼 수 없는 장소(남의 비공개 장소)는 목록에서 빠집니다.
 */
public interface PlanQueryPort {

    List<PlanResult> findByUserId(long userId);

    Optional<PlanResult> findByUserIdAndPublicId(long userId, UUID publicId);

    /**
     * 일정 항목 중 화면에 보이지 않는 것(장소가 지워졌거나 남의 비공개 장소가 됨)의 id. 조회와 같은 기준입니다.
     * 쓰기 전에 이 항목을 빼서, 화면에 없는 항목이 '계획 완료'의 빈 일정 확인이나 개수 제한에 잡히지 않게 합니다.
     */
    Set<Long> findHiddenItemIds(long planId, long userId);
}
