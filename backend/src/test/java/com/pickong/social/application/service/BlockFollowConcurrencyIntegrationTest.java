package com.pickong.social.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.social.application.port.in.RelationCommandUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 차단과 팔로우가 동시에 와도 "차단이 있으면 팔로우는 없다"가 지켜지는지 확인함 (#235 리뷰)
 * 요청마다 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 회원은 끝나고 지움 (follows · user_blocks는 CASCADE)
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class BlockFollowConcurrencyIntegrationTest {

    private static final int ROUNDS = 30;

    @Autowired
    RelationCommandUseCase relationCommandUseCase;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> createdUsers = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        createdUsers.forEach(id -> jdbc.update("DELETE FROM users WHERE id = ?", id));
    }

    @Test
    @DisplayName("A의 팔로우와 B의 차단을 동시에 30번 보내도 차단 · 팔로우가 함께 남지 않고, 팔로워 · 팔로잉 수도 실제와 같음")
    void followAndBlockAtTheSameTime() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                long a = insertUser();
                long b = insertUser();
                String aName = usernameOf(a);
                String bName = usernameOf(b);
                CyclicBarrier start = new CyclicBarrier(2);

                // 두 요청을 최대한 같은 순간에 시작. 어느 쪽이 먼저 끝나도 되고, 업무 오류(404 · 409)는 정상 결과
                Future<?> follow = pool.submit(() -> runQuietly(start, () -> relationCommandUseCase.follow(a, bName)));
                Future<?> block = pool.submit(() -> runQuietly(start, () -> relationCommandUseCase.block(b, aName)));
                follow.get(10, TimeUnit.SECONDS);
                block.get(10, TimeUnit.SECONDS);

                assertThat(count("SELECT count(*) FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?", b, a))
                        .as("%d번째: 차단은 항상 저장됨", round).isEqualTo(1);
                assertThat(count("SELECT count(*) FROM follows WHERE follower_id IN (?, ?) AND followee_id IN (?, ?)", a, b, a, b))
                        .as("%d번째: 차단이 있으면 팔로우는 없어야 됨", round).isZero();
                assertCountersMatch(a);
                assertCountersMatch(b);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("같은 사람을 동시에 두 번 팔로우해도 행은 1개, 팔로워 · 팔로잉 수도 1씩만 늘어남 (#234, 옛 #161)")
    void followTwiceAtTheSameTime() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                long a = insertUser();
                long b = insertUser();
                String bName = usernameOf(b);
                CyclicBarrier start = new CyclicBarrier(2);

                // 두 요청 중 하나는 409 ALREADY_FOLLOWING (두 회원 쌍 잠금으로 한 번에 하나씩 처리됨)
                Future<?> first = pool.submit(() -> runQuietly(start, () -> relationCommandUseCase.follow(a, bName)));
                Future<?> second = pool.submit(() -> runQuietly(start, () -> relationCommandUseCase.follow(a, bName)));
                first.get(10, TimeUnit.SECONDS);
                second.get(10, TimeUnit.SECONDS);

                assertThat(count("SELECT count(*) FROM follows WHERE follower_id = ? AND followee_id = ?", a, b))
                        .as("%d번째: 팔로우 행은 1개", round).isEqualTo(1);
                assertThat(count("SELECT following_count FROM users WHERE id = ?", a)).as("%d번째", round).isEqualTo(1);
                assertThat(count("SELECT follower_count FROM users WHERE id = ?", b)).as("%d번째", round).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // 저장된 팔로워 · 팔로잉 수가 follows 행 수와 같은지
    private void assertCountersMatch(long userId) {
        assertThat(count("SELECT follower_count FROM users WHERE id = ?", userId))
                .isEqualTo(count("SELECT count(*) FROM follows WHERE followee_id = ?", userId));
        assertThat(count("SELECT following_count FROM users WHERE id = ?", userId))
                .isEqualTo(count("SELECT count(*) FROM follows WHERE follower_id = ?", userId));
    }

    private static Object runQuietly(CyclicBarrier start, Runnable action) throws Exception {
        start.await(5, TimeUnit.SECONDS);
        try {
            action.run();
        } catch (BusinessException expected) {
            // 차단이 먼저면 팔로우는 404, 팔로우가 먼저면 차단이 팔로우를 끊음. 둘 다 정상
        }
        return null;
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long insertUser() {
        String username = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        createdUsers.add(id);
        return id;
    }

    private String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, userId);
    }
}
