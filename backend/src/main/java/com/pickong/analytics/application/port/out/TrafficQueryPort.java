package com.pickong.analytics.application.port.out;

import java.time.LocalDate;
import java.util.List;

public interface TrafficQueryPort {

    List<SourceCount> visitorsByFirstSource(LocalDate from, LocalDate to);

    List<DaySource> dailySources(LocalDate from, LocalDate to);

    List<SourceCount> signupsByFirstSource(LocalDate from, LocalDate to);

    record SourceCount(String source, long count) {
    }

    record DaySource(LocalDate date, String source, long count) {
    }
}
