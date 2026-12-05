package com.pickong.plan.application.dto;

import java.time.LocalTime;

/** 일정 장소 하나 (화면용). */
public record PlanItemResult(long id, PlanPlace place, LocalTime fixedTime, boolean visited) {
}
