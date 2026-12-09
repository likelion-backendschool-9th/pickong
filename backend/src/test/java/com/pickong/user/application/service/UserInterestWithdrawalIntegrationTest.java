package com.pickong.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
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

/**
 * 탈퇴 익명화 때 관심사를 지우는지 확인함 (#595)
 * anonymize가 자기 트랜잭션에서 커밋해서 롤백 방식이 아님. 끝나면 넣은 행만 지움
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class UserInterestWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
        // 탈퇴 신청 후 30일이 지나 익명화할 때가 된 회원
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        for (long id : new long[] {me, other}) {
            jdbc.update("INSERT INTO user_interests (user_id, code, created_at) VALUES (?, 'CAFE_TOUR', now()), (?, 'SOLO', now())", id, id);
        }
    }

    @AfterEach
    void tearDown() {
        for (long id : new long[] {me, other}) {
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("익명화하면 그 회원의 관심사만 모두 지워지고, 다른 회원의 관심사는 그대로다")
    void deletesOnlyWithdrawnUsersInterests() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(rows(me)).isZero();
        assertThat(rows(other)).isEqualTo(2);
    }

    private long user() {
        return jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class,
                "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12));
    }

    private int rows(long userId) {
        return jdbc.queryForObject("SELECT count(*) FROM user_interests WHERE user_id = ?", Integer.class, userId);
    }
}
