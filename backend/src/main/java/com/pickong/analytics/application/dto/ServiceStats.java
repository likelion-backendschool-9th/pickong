package com.pickong.analytics.application.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 관리자 대시보드 수치. 일별 목록은 오래된 날짜부터이고 기록이 없는 날은 0.
 * activeUsers7d는 최근 7일에 한 번이라도 온 회원, sources는 최근 14일 유입 출처 상위 5개(source가 null이면 직접 방문)
 */
public record ServiceStats(long todayVisitors, long totalUsers, long totalFeeds, long totalPlaces,
        List<DailyCount> dailyVisitors, List<DailyCount> dailySignups, List<DailyCount> dailyFeeds,
        long activeUsers7d, long todayMemberVisitors, long publicFeeds, long feedsWithPlace,
        List<SourceCount> sources) {

    public record DailyCount(LocalDate date, long count) {
    }

    public record SourceCount(String source, long count) {
    }
}
