package com.pickong.plan.application.dto;

import com.pickong.plan.domain.vo.PlanStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** 일정 하나 (화면용). 장소는 방문 순서대로입니다. */
public record PlanResult(UUID publicId, String title, LocalDate date, String region, String memo, PlanStatus status,
        List<PlanItemResult> items) {
}
