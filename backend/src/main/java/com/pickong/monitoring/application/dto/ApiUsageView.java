package com.pickong.monitoring.application.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record ApiUsageView(OffsetDateTime generatedAt, boolean alertConfigured, List<ApiItem> apis) {

    public record ApiItem(String id, String name, String purpose, int today, int month, int failedMonth,
            Integer monthlyLimit, boolean blockOnLimit, boolean blocked, List<Day> daily, List<Alert> alerts,
            String yearMonth, Integer usagePercent, boolean warning80, boolean reached100) {
    }

    public record Day(String date, int count) {
    }

    public record Alert(int percent, OffsetDateTime sentAt) {
    }
}
