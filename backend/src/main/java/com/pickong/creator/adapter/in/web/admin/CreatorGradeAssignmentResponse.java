package com.pickong.creator.adapter.in.web.admin;

import com.pickong.creator.application.dto.CreatorGradeAssignment;
import com.pickong.creator.domain.vo.CreatorStatus;
import java.math.BigDecimal;

public record CreatorGradeAssignmentResponse(long creatorId, long userId, CreatorStatus status, Long gradeId,
        BigDecimal feeRate) {
    static CreatorGradeAssignmentResponse from(CreatorGradeAssignment assignment) {
        return new CreatorGradeAssignmentResponse(assignment.creatorId(), assignment.userId(), assignment.status(),
                assignment.gradeId(), assignment.feeRate());
    }
}
