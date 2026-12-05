package com.pickong.monitoring.application.dto;

import java.time.Instant;
import java.util.List;

public record SystemStatus(Instant checkedAt, List<ComponentStatus> components, long uptimeSeconds,
        long memoryUsedMb, long memoryMaxMb, long diskFreeGb, long diskTotalGb,
        long importRuns24h, long importFailures24h, boolean alertConfigured) {
}
