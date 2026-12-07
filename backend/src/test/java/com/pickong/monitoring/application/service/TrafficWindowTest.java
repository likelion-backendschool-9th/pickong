package com.pickong.monitoring.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.monitoring.application.dto.SystemStatus.Traffic;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TrafficWindowTest {

    private final TrafficWindow window = new TrafficWindow();
    private final Instant now = Instant.parse("2026-12-07T03:00:00Z");

    @Test
    @DisplayName("5xx와 1초 이상을 세고, p95는 그 구간 상한이다")
    void countsErrorsAndSlowCalls() {
        for (int i = 0; i < 90; i++) {
            window.record(now, i == 0 ? 499 : 200, 10);
        }
        for (int i = 0; i < 4; i++) {
            window.record(now, 200, 1_500);
        }
        window.record(now, 500, 1_500);
        for (int i = 0; i < 5; i++) {
            window.record(now, 200, 15_000);
        }

        Traffic traffic = window.snapshot(now);
        assertThat(traffic.requests24h()).isEqualTo(100);
        assertThat(traffic.serverErrors24h()).isEqualTo(1);
        assertThat(traffic.slowRequests24h()).isEqualTo(10);
        assertThat(traffic.p95Ms()).isEqualTo(2_000);
    }

    @Test
    @DisplayName("10초를 넘는 요청이 95%면 그 중 가장 긴 시간을 쓴다")
    void openBucketUsesTheLongest() {
        window.record(now, 200, 30_000);
        assertThat(window.snapshot(now).p95Ms()).isEqualTo(30_000);
    }

    @Test
    @DisplayName("24시간이 지난 분은 빼고, 요청이 없으면 p95는 0이다")
    void dropsMinutesOlderThanADay() {
        window.record(now.minusSeconds(24 * 60 * 60 + 60), 500, 5_000);
        Traffic traffic = window.snapshot(now);
        assertThat(traffic.requests24h()).isZero();
        assertThat(traffic.serverErrors24h()).isZero();
        assertThat(traffic.p95Ms()).isZero();
    }
}
