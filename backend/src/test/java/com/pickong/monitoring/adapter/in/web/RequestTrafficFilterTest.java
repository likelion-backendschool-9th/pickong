package com.pickong.monitoring.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.monitoring.application.port.in.TrafficRecordUseCase;
import com.pickong.monitoring.application.dto.SystemStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RequestTrafficFilterTest {

    private final List<Integer> statuses = new ArrayList<>();
    private final TrafficRecordUseCase traffic = new TrafficRecordUseCase() {
        @Override
        public void record(Instant at, int status, long durationMs) {
            statuses.add(status);
        }

        @Override
        public SystemStatus.Traffic last24h(Instant now) {
            return null;
        }
    };
    private final RequestTrafficFilter filter = new RequestTrafficFilter(traffic, Clock.fixed(Instant.parse("2026-12-07T00:00:00Z"), ZoneOffset.UTC));

    @Test
    @DisplayName("정상 응답은 응답 상태 코드를 남긴다")
    void recordsResponseStatus() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/feeds"), response, (req, res) -> response.setStatus(404));
        assertThat(statuses).containsExactly(404);
    }

    @Test
    @DisplayName("처리되지 않은 예외로 끝나면 응답 상태가 200이어도 500으로 남기고 예외는 그대로 던진다")
    void uncaughtExceptionCountsAsServerError() {
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/feeds"), response, (req, res) -> {
            throw new IllegalStateException("필터 단계 예외");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(statuses).containsExactly(500);
    }

    @Test
    @DisplayName("액추에이터 경로는 세지 않는다")
    void skipsActuator() throws Exception {
        filter.doFilter(new MockHttpServletRequest("GET", "/actuator/health"), new MockHttpServletResponse(), (req, res) -> { });
        assertThat(statuses).isEmpty();
    }
}
