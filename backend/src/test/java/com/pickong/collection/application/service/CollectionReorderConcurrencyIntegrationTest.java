package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.dto.ReorderCollectionsCommand;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 같은 회원의 컬렉션 순서 바꾸기(PUT /collections/reorder, #584)가 동시에 와도 서로 덮어쓰지 않는지 확인합니다.
 * <p>잠금(SELECT … FOR UPDATE)은 트랜잭션이 끝날 때 풀리므로, 조회부터 번호 매기기까지 서비스의 한 트랜잭션 안에 있어야 합니다.
 * 두 요청이 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 데이터는 끝나고 지웁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CollectionReorderConcurrencyIntegrationTest {

    private static final int ROUNDS = 30;

    @Autowired
    CollectionCommandUseCase collections;

    @Autowired
    TransactionTemplate transactions;

    @Autowired
    JdbcTemplate jdbc;

    private ExecutorService pool;
    private long user;

    @BeforeEach
    void setUp() {
        pool = Executors.newFixedThreadPool(2);
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        user = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class,
                username, username + "@example.com");
    }

    @AfterEach
    void cleanUp() {
        pool.shutdownNow();
        jdbc.update("DELETE FROM collections WHERE owner_id = ?", user);
        jdbc.update("DELETE FROM users WHERE id = ?", user);
    }

    @Test
    @DisplayName("첫 요청이 커밋하기 전에는 둘째 요청이 잠금에서 기다리고, 커밋 뒤 바뀐 순서를 기준으로 처리한다")
    void secondWaitsAndUsesCommittedOrder() throws Exception {
        Map<String, String> ids = insertCollections("A", "B", "C");
        CountDownLatch reordered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);

        // 첫 요청: C를 앞으로 (A, B, C → C, A, B). 커밋하지 않고 잠금을 쥔 채 기다림
        Future<?> first = pool.submit(() -> transactions.executeWithoutResult(status -> {
            collections.reorderCollections(reorder(ids, "C"));
            reordered.countDown();
            await(release);
        }));
        assertThat(reordered.await(10, TimeUnit.SECONDS)).isTrue();
        // 둘째 요청: 테스트 트랜잭션 없이 서비스 자체 트랜잭션으로 B를 앞으로
        Future<?> second = pool.submit(() -> collections.reorderCollections(reorder(ids, "B")));

        awaitLockWait();
        assertThat(second.isDone()).as("둘째 요청은 첫 요청의 행 잠금에서 기다림").isFalse();
        release.countDown();
        first.get(10, TimeUnit.SECONDS);
        second.get(10, TimeUnit.SECONDS);

        // 커밋된 C, A, B 기준이면 B, C, A. 잠금 전에 읽은 A, B, C 기준이었다면 B, A, C
        assertThat(order()).containsExactly("B", "C", "A");
        assertThat(sortOrders()).containsExactly(0, 1, 2);
    }

    @Test
    @DisplayName("두 요청이 동시에 와도 결과는 어느 한쪽 뒤에 다른 쪽을 처리한 순서이고, 번호가 겹치지 않는다 (30번)")
    void concurrentReordersSerialize() throws Exception {
        for (int round = 0; round < ROUNDS; round++) {
            jdbc.update("DELETE FROM collections WHERE owner_id = ?", user);
            Map<String, String> ids = insertCollections("A", "B", "C", "D");
            CyclicBarrier start = new CyclicBarrier(2);

            Future<?> first = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return collections.reorderCollections(reorder(ids, "C", "A"));
            });
            Future<?> second = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return collections.reorderCollections(reorder(ids, "D", "B"));
            });
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);

            // [C, A] 뒤 [D, B]: C, A, B, D → D, B, C, A / [D, B] 뒤 [C, A]: D, B, A, C → C, A, D, B
            assertThat(order()).as("%d번째: 한쪽씩 처리한 결과", round)
                    .isIn(List.of("D", "B", "C", "A"), List.of("C", "A", "D", "B"));
            assertThat(sortOrders()).as("%d번째: 0부터 겹치지 않는 번호", round).containsExactly(0, 1, 2, 3);
        }
    }

    private ReorderCollectionsCommand reorder(Map<String, String> ids, String... titles) {
        return new ReorderCollectionsCommand(user, Arrays.stream(titles).map(ids::get).toList());
    }

    /** 제목 → 공개 id. 넣은 순서대로 맨 아래에 붙습니다(sort_order 기본값). */
    private Map<String, String> insertCollections(String... titles) {
        return Arrays.stream(titles).collect(Collectors.toMap(title -> title, title -> jdbc.queryForObject(
                "INSERT INTO collections (owner_id, title) VALUES (?, ?) RETURNING CAST(public_id AS TEXT)",
                String.class, user, title)));
    }

    private List<String> order() {
        return jdbc.queryForList("SELECT title FROM collections WHERE owner_id = ? ORDER BY sort_order, id", String.class, user);
    }

    private List<Integer> sortOrders() {
        return jdbc.queryForList("SELECT sort_order FROM collections WHERE owner_id = ? ORDER BY sort_order", Integer.class, user);
    }

    /** 다른 연결이 컬렉션 행 잠금(SELECT … FOR UPDATE)을 기다리기 시작할 때까지 기다립니다. */
    private void awaitLockWait() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            Long waiting = jdbc.queryForObject("""
                    SELECT count(*) FROM pg_stat_activity
                     WHERE datname = current_database()
                       AND pid <> pg_backend_pid()
                       AND wait_event_type = 'Lock'
                       AND query LIKE '%FROM collections%'
                       AND query LIKE '%FOR UPDATE%'
                    """, Long.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(20);
        }
        throw new AssertionError("10초 안에 잠금 대기가 생기지 않았습니다");
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("트랜잭션을 너무 오래 열어 두었습니다");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
