package com.pickong.monitoring.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.monitoring.application.dto.SystemStatus.Job;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class JobRunsTest {

    private final JobRuns runs = new JobRuns();
    private final Instant now = Instant.parse("2026-12-07T03:00:00Z");

    @Test
    @DisplayName("한 번도 안 돌았으면 실행 시각과 결과가 없고 예정 시각만 있다")
    void neverRunKeepsOnlyTheNextTime() {
        runs.plan("결제 승인 복구", now.plusSeconds(60));

        Job job = only();
        assertThat(job.lastRunAt()).isNull();
        assertThat(job.lastResult()).isNull();
        assertThat(job.lastDurationMs()).isNull();
        assertThat(job.nextRunAt()).isEqualTo(now.plusSeconds(60));
        assertThat(job.failures24h()).isZero();
    }

    @Test
    @DisplayName("실패는 24시간만 세고, 성공해도 그 횟수는 남는다")
    void countsRecentFailures() {
        runs.finish("방문 기록 정리", now.minusSeconds(25 * 60 * 60), false, 10, now);
        runs.finish("방문 기록 정리", now.minusSeconds(60), false, 20, now.plusSeconds(60));
        runs.finish("방문 기록 정리", now, true, 30, now.plusSeconds(120));

        Job job = only();
        assertThat(job.lastResult()).isEqualTo(Job.Result.SUCCESS);
        assertThat(job.lastDurationMs()).isEqualTo(30);
        assertThat(job.failures24h()).isEqualTo(1);
        assertThat(job.nextRunAt()).isEqualTo(now.plusSeconds(120));
    }

    private Job only() {
        List<Job> jobs = runs.snapshot(now);
        assertThat(jobs).hasSize(1);
        return jobs.get(0);
    }
}
