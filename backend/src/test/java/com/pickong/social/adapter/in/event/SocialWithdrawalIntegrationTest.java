package com.pickong.social.adapter.in.event;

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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 탈퇴 익명화 → UserWithdrawnEvent → SocialWithdrawalListener 흐름을 실제로 확인합니다 (#103).
 * anonymize가 자기 트랜잭션에서 커밋하므로 롤백 방식이 아닙니다. 끝나면 넣은 행만 지웁니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class SocialWithdrawalIntegrationTest {

    @Autowired
    UserWithdrawalUseCase withdrawals;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long friend;
    private long other;

    @BeforeEach
    void setUp() {
        me = user();
        friend = user();
        other = user();
        jdbc.update("UPDATE users SET status = 'WITHDRAWN_PENDING', withdrawal_requested_at = now() - interval '31 days' WHERE id = ?", me);
        // 나와 friend는 서로 팔로우, other는 friend를 팔로우
        follow(me, friend);
        follow(friend, me);
        follow(other, friend);
    }

    @AfterEach
    void tearDown() {
        for (long id : new long[] {me, friend, other}) {
            jdbc.update("DELETE FROM users WHERE id = ?", id);
        }
    }

    @Test
    @DisplayName("익명화하면 그 회원의 팔로우를 양쪽 모두 지우고 상대 숫자를 줄이며, 다른 팔로우는 남는다")
    void removesFollowsBothWays() {
        assertThat(withdrawals.anonymize(me)).isTrue();

        assertThat(count("SELECT count(*) FROM follows WHERE follower_id = ? OR followee_id = " + me, me)).isZero();
        assertThat(count("SELECT following_count FROM users WHERE id = ?", me)).isZero();
        assertThat(count("SELECT follower_count FROM users WHERE id = ?", me)).isZero();
        assertThat(count("SELECT following_count FROM users WHERE id = ?", friend)).isZero();
        assertThat(count("SELECT follower_count FROM users WHERE id = ?", friend)).isOne();
        assertThat(count("SELECT following_count FROM users WHERE id = ?", other)).isOne();
    }

    private void follow(long follower, long followee) {
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", follower, followee);
        jdbc.update("UPDATE users SET following_count = following_count + 1 WHERE id = ?", follower);
        jdbc.update("UPDATE users SET follower_count = follower_count + 1 WHERE id = ?", followee);
    }

    private int count(String sql, long id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }

    private long user() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }
}
