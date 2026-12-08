package com.pickong.analytics.application.port.out;

import java.time.LocalDate;
import java.util.List;

public interface TrafficQueryPort {

    List<SourceCount> visitorsByFirstSource(LocalDate from, LocalDate to);

    List<DaySource> dailySources(LocalDate from, LocalDate to);

    List<SourceCount> signupsByFirstSource(LocalDate from, LocalDate to);

    List<VisitSplit> visitSplit(LocalDate from, LocalDate to);

    ActiveMembers activeMembers(LocalDate mauFrom, LocalDate wauFrom, LocalDate asOf);

    List<CohortSize> cohortSizes(LocalDate from, LocalDate to);

    List<CohortWeek> cohortRetained(LocalDate from, LocalDate to, LocalDate asOf);

    record SourceCount(String source, long count) {
    }

    record DaySource(LocalDate date, String source, long count) {
    }

    record VisitSplit(LocalDate date, long members, long guests) {
    }

    record ActiveMembers(long dau, long wau, long mau) {
    }

    record CohortSize(LocalDate weekStart, long size) {
    }

    /** weekOffset 1은 가입 다음 주 */
    record CohortWeek(LocalDate weekStart, int weekOffset, long retained) {
    }
}
