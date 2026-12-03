package com.pickong.plan.application.dto;

import java.util.List;

/** 일정 만들기. date는 YYYY-MM-DD, items가 null이면 빈 일정입니다. */
public record CreatePlanCommand(long userId, String title, String date, String region, String memo,
        List<PlanItemInput> items) {
}
