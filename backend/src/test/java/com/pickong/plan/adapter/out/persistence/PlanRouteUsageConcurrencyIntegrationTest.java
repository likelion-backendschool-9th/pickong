package com.pickong.plan.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.plan.application.port.out.PlanRouteUsagePort;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 동선 추천 하루 제한(#416)의 동시 요청: 여러 요청이 한꺼번에 와도 회원 잠금으로 제한을 넘지 않습니다.
 * 실제로 커밋해야 잠금이 겹치므로 롤백하지 않고, 끝나면 넣은 행을 지웁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class PlanRouteUsageConcurrencyIntegrationTest {

    @Autowired
    PlanRouteUsagePort usage;

    @Autowired
    JdbcTemplate jdbc;

    private long user;

    @BeforeEach
    void setUp() {
        String username = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        user = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class, username,
                username + "@example.com");
    }

    @AfterEach
    void tearDown() {
        jdbc.update("DELETE FROM plan_route_walking_uses WHERE user_id = ?", user);
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    @Test
    @DisplayName("한꺼번에 12번 와도 5번만 통과하고 이력도 5개")
    void concurrentRequestsDoNotExceedLimit() throws Exception {
        OffsetDateTime since = OffsetDateTime.now().minusHours(1);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> results = new ArrayList<>();
        int passed = 0;
        try (ExecutorService executor = Executors.newFixedThreadPool(12)) {
            for (int i = 0; i < 12; i++) {
                results.add(executor.submit(() -> {
                    start.await();
                    return usage.tryUse(user, since, OffsetDateTime.now(), 5);
                }));
            }
            start.countDown();
            for (Future<Boolean> result : results) {
                if (result.get()) {
                    passed++;
                }
            }
        }

        assertThat(passed).isEqualTo(5);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM plan_route_walking_uses WHERE user_id = ?", Integer.class, user))
                .isEqualTo(5);
    }
}
