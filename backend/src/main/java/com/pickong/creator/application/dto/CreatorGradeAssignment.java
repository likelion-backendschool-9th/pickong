package com.pickong.creator.application.dto;

import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.vo.CreatorStatus;
import java.math.BigDecimal;

public record CreatorGradeAssignment(long creatorId, long userId, CreatorStatus status, Long gradeId,
        BigDecimal feeRate) {
    public static CreatorGradeAssignment of(Creator creator, BigDecimal feeRate) {
        return new CreatorGradeAssignment(creator.getId(), creator.getUserId(), creator.getStatus(),
                creator.getGradeId(), feeRate);
    }
}
