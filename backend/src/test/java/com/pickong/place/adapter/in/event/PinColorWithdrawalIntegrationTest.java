package com.pickong.place.adapter.in.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;

import com.pickong.TestcontainersConfiguration;
import com.pickong.place.application.port.in.PinColorUseCase;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 탈퇴 익명화(UserWithdrawalUseCase.anonymize) → UserWithdrawnEvent → PinColorWithdrawalListener 흐름을 실제로 확인합니다 (#260).
 * <p>
 * anonymize가 자기 트랜잭션에서 커밋하므로 이 테스트는 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PinColorWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    JdbcTemplate jdbc;

    /** 진짜 동작을 그대로 쓰되, 정리 실패 테스트에서만 예외를 던지게 바꿉니다 */
    @MockitoSpyBean
    PinColorUseCase pinColors;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        for (long id : new long[] {me, other}) {
            jdbc.update("INSERT INTO user_saved_pin_colors (user_id, visit_status, pin_color) VALUES (?, 'WANT_TO_GO', 'ROSE'), (?, 'VISITED', 'INK')", id, id);
            jdbc.update("INSERT INTO user_category_pin_colors (user_id, category, pin_color) VALUES (?, 'CAFE', 'TEAL')", id);
        }
    }

    @AfterEach
    void tearDown() {
        for (long id : new long[] {me, other}) {
            jdbc.update("DELETE FROM user_saved_pin_colors WHERE user_id = ?", id);
            jdbc.update("DELETE FROM user_category_pin_colors WHERE user_id = ?", id);
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("익명화하면 그 회원의 핀 색 설정이 모두 지워지고, 다른 회원의 설정은 그대로다")
    void deletesOnlyWithdrawnUsersPinColors() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(status(me)).isEqualTo("WITHDRAWN");
        assertThat(pinRows(me)).isZero();
        assertThat(pinRows(other)).isEqualTo(3);
    }

    @Test
    @DisplayName("핀 색 설정이 없는 회원도 익명화된다 (지울 것이 없으면 아무것도 하지 않음)")
    void nothingToDelete() {
        jdbc.update("DELETE FROM user_saved_pin_colors WHERE user_id = ?", me);
        jdbc.update("DELETE FROM user_category_pin_colors WHERE user_id = ?", me);

        assertThat(withdrawals.anonymize(me)).isTrue();
        assertThat(status(me)).isEqualTo("WITHDRAWN");
    }

    @Test
    @DisplayName("핀 색 정리가 실패하면 익명화도 되돌아가 회원은 탈퇴 중으로 남는다 (같은 트랜잭션)")
    void rollsBackAnonymizationWhenCleanupFails() {
        doThrow(new IllegalStateException("핀 색 정리 실패")).when(pinColors).deleteAllOf(me);

        assertThatThrownBy(() -> withdrawals.anonymize(me)).isInstanceOf(IllegalStateException.class);

        assertThat(status(me)).isEqualTo("WITHDRAWN_PENDING");
        assertThat(pinRows(me)).isEqualTo(3);
    }

    private long user() {
        String name = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, name, name + "@example.com");
    }

    private String status(long id) {
        return jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, id);
    }

    private int pinRows(long id) {
        return jdbc.queryForObject("""
                SELECT (SELECT count(*) FROM user_saved_pin_colors WHERE user_id = ?)
                     + (SELECT count(*) FROM user_category_pin_colors WHERE user_id = ?)
                """, Integer.class, id, id);
    }
}
