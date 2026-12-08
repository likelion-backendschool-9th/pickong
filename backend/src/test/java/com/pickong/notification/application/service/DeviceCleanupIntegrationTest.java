package com.pickong.notification.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.notification.application.port.in.DeviceUseCase;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 오래 쓰지 않은 푸시 기기 정리(DeviceUseCase.deleteStale, #383). HTTP를 거치지 않는 유스케이스라 기기를 직접 넣어 확인합니다.
 * 정리는 회원과 상관없이 지우므로 실제로 커밋하고, 끝나면 넣은 회원(기기는 외래 키로 함께)을 지웁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DeviceCleanupIntegrationTest {

    @Autowired
    DeviceUseCase deviceUseCase;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = insertUser();
        other = insertUser();
    }

    @AfterEach
    void cleanUp() {
        jdbc.update("DELETE FROM users WHERE id IN (?, ?)", me, other);
    }

    @Test
    @DisplayName("마지막 사용이 15일보다 오래된 기기만 회원과 상관없이 지움 (로그인 유지 7일보다 길게 두어 15일 안의 기기는 남김)")
    void deleteStale() {
        insertDevice(me, "stale-mine", "16 days");
        insertDevice(me, "recent-mine", "14 days");
        insertDevice(me, "now-mine", "0 days");
        insertDevice(other, "stale-other", "16 days");

        assertThat(deviceUseCase.deleteStale()).isGreaterThanOrEqualTo(2);

        assertThat(count("stale-mine")).isZero();
        assertThat(count("stale-other")).isZero();
        assertThat(count("recent-mine")).isEqualTo(1);
        assertThat(count("now-mine")).isEqualTo(1);
    }

    private void insertDevice(long userId, String token, String age) {
        jdbc.update("""
                INSERT INTO user_devices (user_id, device_token, platform, name, last_active_at)
                VALUES (?, ?, 'WEB', '테스트', now() - CAST(? AS interval))
                """, userId, token + "-" + userId, age);
    }

    private int count(String token) {
        return jdbc.queryForObject("SELECT count(*) FROM user_devices WHERE device_token LIKE ?", Integer.class, token + "-%");
    }

    private long insertUser() {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }
}
