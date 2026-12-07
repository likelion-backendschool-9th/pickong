package com.pickong.creator.adapter.in.web.admin;

import com.pickong.creator.application.dto.CreatorGradeView;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

public record CreatorGradeResponse(long id, String name, BigDecimal feeRate, OffsetDateTime createdAt) {
    static CreatorGradeResponse from(CreatorGradeView view) {
        return new CreatorGradeResponse(view.id(), view.name(), view.feeRate(), view.createdAt());
    }
}
