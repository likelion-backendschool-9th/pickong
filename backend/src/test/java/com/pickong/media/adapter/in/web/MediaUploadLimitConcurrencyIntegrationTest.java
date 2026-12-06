package com.pickong.media.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaUploadUseCase;
import com.pickong.media.domain.MediaErrorCode;
import com.pickong.media.domain.vo.MediaPurpose;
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
 * 상한 직전에 발급 요청이 한꺼번에 와도 남은 횟수만큼만 성공하는지 확인함 (#354)
 * 회원별 잠금이 없으면 여러 요청이 같은 횟수를 읽고 모두 통과함
 * 요청마다 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 데이터는 끝나고 지움. 저장소는 가짜
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, MediaUploadIntegrationTest.FakeStorageConfig.class})
class MediaUploadLimitConcurrencyIntegrationTest {

    private static final int ROUNDS = 10;
    private static final int REQUESTS = 8;

    @Autowired
    MediaUploadUseCase mediaUploadUseCase;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> createdUsers = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        // 발급 이력은 회원과 함께 지워짐 (ON DELETE CASCADE). 사진 기록은 먼저 지움
        for (Long userId : createdUsers) {
            jdbc.update("DELETE FROM media_files WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    @Test
    @DisplayName("한 번 남았을 때 8개 요청이 동시에 와도 매번 하나만 발급됨")
    void onlyOneSucceedsAtTheLastSlot() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(REQUESTS);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                long me = insertUser();
                jdbc.update("""
                        INSERT INTO media_upload_issues (user_id, issued_at)
                        SELECT ?, now() FROM generate_series(1, 29)
                        """, me);
                CyclicBarrier start = new CyclicBarrier(REQUESTS);

                List<Future<Boolean>> results = new ArrayList<>();
                for (int i = 0; i < REQUESTS; i++) {
                    results.add(pool.submit(() -> {
                        start.await(5, TimeUnit.SECONDS);
                        try {
                            // 컨트롤러와 같은 4개짜리 호출. 3개짜리 default 메서드는 트랜잭션 프록시를 거치지 않음
                            mediaUploadUseCase.issueUploadUrl(me, "image/jpeg", 100, MediaPurpose.FEED);
                            return true;
                        } catch (BusinessException e) {
                            assertThat(e.getErrorCode()).isEqualTo(MediaErrorCode.UPLOAD_LIMIT_EXCEEDED);
                            return false;
                        }
                    }));
                }
                int succeeded = 0;
                for (Future<Boolean> result : results) {
                    if (result.get(10, TimeUnit.SECONDS)) {
                        succeeded++;
                    }
                }

                assertThat(succeeded).as("%d번째: 성공한 발급 수", round).isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM media_upload_issues WHERE user_id = ?", Long.class, me))
                        .as("%d번째: 발급 이력", round).isEqualTo(30);
                assertThat(jdbc.queryForObject("SELECT count(*) FROM media_files WHERE user_id = ?", Long.class, me))
                        .as("%d번째: 사진 기록", round).isEqualTo(1);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private long insertUser() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        createdUsers.add(id);
        return id;
    }
}
