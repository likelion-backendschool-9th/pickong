package com.pickong.analytics.application.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 유입. 방문자는 기간 안 첫 출처 하나, 가입은 첫 방문 출처.
 * 직접 방문은 source가 null이고 일별 키는 빈 문자열
 */
public record InflowReport(int days, LocalDate from, LocalDate to, OffsetDateTime generatedAt, long visitors,
        long previousVisitors, long signups, long previousSignups, List<Source> sources, List<Day> daily) {

    public record Source(String source, long visitors, long signups, long previousVisitors) {
    }

    public record Day(LocalDate date, long visitors, Map<String, Long> bySource) {
    }
}
