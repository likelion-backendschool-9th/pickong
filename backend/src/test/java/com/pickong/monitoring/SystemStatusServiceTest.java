package com.pickong.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.monitoring.application.dto.ComponentStatus;
import com.pickong.monitoring.application.dto.ComponentStatus.State;
import com.pickong.monitoring.application.port.out.AlertPort;
import com.pickong.monitoring.application.port.out.HealthProbePort;
import com.pickong.monitoring.application.service.SystemStatusService;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class SystemStatusServiceTest {

    private final List<String> sent = new ArrayList<>();
    private State database = State.UP;
    private boolean configured = true;
    private boolean sendSucceeds = true;

    private final SystemStatusService service = new SystemStatusService(new HealthProbePort() {
        @Override
        public List<ComponentStatus> probe() {
            return List.of(new ComponentStatus("DB", database, 1L), new ComponentStatus("Redis", State.NOT_CONFIGURED, null));
        }

        @Override
        public long[] importRunsLast24h() {
            throw new IllegalStateException("db down");
        }
    }, new AlertPort() {
        @Override
        public boolean isConfigured() {
            return configured;
        }

        @Override
        public boolean send(String message) {
            if (sendSucceeds) {
                sent.add(message);
            }
            return sendSucceeds;
        }
    }, Clock.systemUTC());

    @Test
    @DisplayName("두 번 연속 실패해야 한 번 알리고, 돌아오면 한 번 더 알린다")
    void alertsOnceAndRecovers() {
        database = State.DOWN;
        service.checkAndAlert();
        assertThat(sent).isEmpty();

        service.checkAndAlert();
        service.checkAndAlert();
        assertThat(sent).containsExactly("🔴 [찜콩] DB 연결 실패");

        database = State.UP;
        service.checkAndAlert();
        service.checkAndAlert();
        assertThat(sent).containsExactly("🔴 [찜콩] DB 연결 실패", "🟢 [찜콩] DB 정상화");
    }

    @Test
    @DisplayName("보내지 못한 알림은 다음 확인 때 다시 보낸다")
    void retriesWhenSendFails() {
        database = State.DOWN;
        sendSucceeds = false;
        service.checkAndAlert();
        service.checkAndAlert();

        sendSucceeds = true;
        service.checkAndAlert();

        assertThat(sent).containsExactly("🔴 [찜콩] DB 연결 실패");
    }

    @Test
    @DisplayName("알림 설정이 없으면 보내지 않고, DB 조회가 실패해도 상태는 응답한다")
    void quietWithoutWebhook() {
        configured = false;
        database = State.DOWN;
        service.checkAndAlert();
        service.checkAndAlert();

        assertThat(sent).isEmpty();
        assertThat(service.getStatus().importRuns24h()).isZero();
    }
}
