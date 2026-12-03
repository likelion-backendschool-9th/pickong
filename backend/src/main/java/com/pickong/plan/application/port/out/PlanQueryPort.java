package com.pickong.plan.application.port.out;

import com.pickong.plan.application.dto.PlanResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 일정 화면 조회. 장소 표시 정보를 places에서 함께 읽습니다.
 * 삭제됐거나 이제 볼 수 없는 장소(남의 비공개 장소)는 목록에서 빠집니다.
 */
public interface PlanQueryPort {

    List<PlanResult> findByUserId(long userId);

    Optional<PlanResult> findByUserIdAndPublicId(long userId, UUID publicId);
}
