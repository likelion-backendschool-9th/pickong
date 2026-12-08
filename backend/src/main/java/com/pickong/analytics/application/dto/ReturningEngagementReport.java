package com.pickong.analytics.application.dto;

import java.time.LocalDate;
import java.util.List;

public record ReturningEngagementReport(
        LocalDate from, LocalDate to, Status status, boolean limited, List<Page> pages
) {
    public enum Status { AVAILABLE, NOT_CONFIGURED, UNAVAILABLE }

    public record Page(String path, long activeUsers, double averageEngagementSeconds, double engagementSeconds) {}
}
