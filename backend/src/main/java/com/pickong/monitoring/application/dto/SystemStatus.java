package com.pickong.monitoring.application.dto;

import com.pickong.payment.application.dto.PaymentMode;
import java.time.Instant;
import java.util.List;

public record SystemStatus(Instant checkedAt, List<ComponentStatus> components, long uptimeSeconds,
        long memoryUsedMb, long memoryMaxMb, long diskFreeGb, long diskTotalGb,
        long importRuns24h, long importFailures24h, boolean alertConfigured,
        App app, Traffic traffic, List<Job> jobs, RefreshReuse refreshReuse) {

    public enum AppEnvironment {
        PROD, DEV, LOCAL
    }

    public record App(AppEnvironment environment, String version, String commit, Instant builtAt,
            PaymentMode paymentMode) {
    }

    public record Traffic(long requests24h, long serverErrors24h, long slowRequests24h, long p95Ms) {
    }

    /**
     * 최근 {@code days}일(오늘 포함, 한국 시간) Refresh Token 재사용 · 유예 재발급 집계(#540). 집계를 읽지 못하면 응답에서 null.
     *
     * @param graceRetries    재발급 응답을 못 받은 재시도로 보고 세션을 유지한 수
     * @param revoked         재사용(탈취 의심)으로 세션을 폐기한 수
     * @param revokedByReason 세션 폐기의 원인별 수 (GRACE_EXPIRED · SESSION_ENDED · CONCURRENT, 있는 것만)
     * @param elapsed         폐기 후 다시 오기까지 걸린 시간 구간별 수 (모든 구간, 짧은 순)
     */
    public record RefreshReuse(int days, long graceRetries, long revoked, List<ReasonCount> revokedByReason,
            List<BucketCount> elapsed) {

        public record ReasonCount(String reason, long count) {
        }

        public record BucketCount(String bucket, long graceRetries, long revoked) {
        }
    }

    /** 한 번도 안 돌았으면 lastRunAt, lastResult, lastDurationMs 가 null */
    public record Job(String name, Instant lastRunAt, Result lastResult, Long lastDurationMs, Instant nextRunAt,
            long failures24h) {

        public enum Result {
            SUCCESS, FAILED
        }
    }
}
