package com.pickong.analytics.application.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** 재방문. asOf는 어제이고 활성 회원은 그날까지. 끝나지 않은 주는 retained에 없음 */
public record RetentionReport(OffsetDateTime generatedAt, LocalDate asOf, long dau, long wau, long mau,
        List<Day> daily, List<Cohort> cohorts) {

    public record Day(LocalDate date, long members, long guests) {
    }

    /** retained[k]는 가입 다음 주부터 k+1주째. 그 주 일요일이 asOf 이전이면 넣고 없으면 0 */
    public record Cohort(LocalDate weekStart, long size, List<Long> retained) {
    }
}
