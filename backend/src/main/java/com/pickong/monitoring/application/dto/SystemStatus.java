package com.pickong.monitoring.application.dto;

import com.pickong.payment.application.dto.PaymentMode;
import java.time.Instant;
import java.util.List;

public record SystemStatus(Instant checkedAt, List<ComponentStatus> components, long uptimeSeconds,
        long memoryUsedMb, long memoryMaxMb, long diskFreeGb, long diskTotalGb,
        long importRuns24h, long importFailures24h, boolean alertConfigured,
        App app, Traffic traffic, List<Job> jobs) {

    public enum AppEnvironment {
        PROD, DEV, LOCAL
    }

    public record App(AppEnvironment environment, String version, String commit, Instant builtAt,
            PaymentMode paymentMode) {
    }

    public record Traffic(long requests24h, long serverErrors24h, long slowRequests24h, long p95Ms) {
    }

    /** 한 번도 안 돌았으면 lastRunAt, lastResult, lastDurationMs 가 null */
    public record Job(String name, Instant lastRunAt, Result lastResult, Long lastDurationMs, Instant nextRunAt,
            long failures24h) {

        public enum Result {
            SUCCESS, FAILED
        }
    }
}
