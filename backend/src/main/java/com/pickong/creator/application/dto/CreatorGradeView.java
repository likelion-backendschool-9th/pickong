package com.pickong.creator.application.dto;

import com.pickong.creator.domain.model.CreatorGrade;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CreatorGradeView(long id, String name, BigDecimal feeRate, OffsetDateTime createdAt) {
    public static CreatorGradeView from(CreatorGrade grade) {
        return new CreatorGradeView(grade.getId(), grade.getName(), grade.getFeeRate(), grade.getCreatedAt());
    }
}
