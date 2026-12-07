package com.pickong.monitoring.adapter.in.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RecordingTaskSchedulerTest {

    private static final Instant START = Instant.parse("2026-12-07T00:00:00Z");

    @Test
    @DisplayName("fixedRate의 다음 시각은 끝난 시각이 아니라 예정 시각에 주기를 더한 값이다")
    void nextIsPlannedTimePlusPeriod() {
        Instant planned = START.plus(Duration.ofMinutes(1));
        Instant endedAfter20Seconds = START.plusSeconds(20);
        assertThat(RecordingTaskScheduler.nextFixedRate(planned, endedAfter20Seconds)).isEqualTo(planned);
    }

    @Test
    @DisplayName("작업이 주기보다 오래 걸려 다음 예정 시각이 지났으면 지금으로 본다")
    void overrunMeansRunAgainNow() {
        Instant planned = START.plus(Duration.ofMinutes(1));
        Instant endedAfter90Seconds = START.plusSeconds(90);
        assertThat(RecordingTaskScheduler.nextFixedRate(planned, endedAfter90Seconds)).isEqualTo(endedAfter90Seconds);
    }

    @Test
    @DisplayName("정확히 예정 시각에 끝나면 그 시각을 그대로 쓴다")
    void endingExactlyOnPlannedTime() {
        Instant planned = START.plus(Duration.ofMinutes(1));
        assertThat(RecordingTaskScheduler.nextFixedRate(planned, planned)).isEqualTo(planned);
    }
}
