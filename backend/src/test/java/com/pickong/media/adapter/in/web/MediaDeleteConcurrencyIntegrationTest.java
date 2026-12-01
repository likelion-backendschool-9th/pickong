package com.pickong.media.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.CreateFeedCommand;
import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.media.application.port.in.MediaDeleteUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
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
 * 사진 삭제와 그 사진으로 게시물 작성이 동시에 와도 둘 중 하나만 성공하는지 확인함 (#268 리뷰, #273)
 * 두 쪽 모두 사진 행을 잠그고 확인해서: 작성이 먼저면 삭제가 409, 삭제가 먼저면 작성이 404
 * 실제로는 게시물 작성이 사진을 잠그기 전에 하는 일이 많아 거의 항상 삭제가 먼저 잠금(작성이 404).
 * 그래서 "작성이 먼저" 분기는 드물게만 실행되지만, 잠금을 빼면 이 테스트가 실패해서 회귀는 잡음 (#274 리뷰에서 확인)
 * 요청마다 실제로 커밋돼야 경쟁이 생겨서 테스트 전체를 트랜잭션으로 감싸지 않고, 만든 데이터는 끝나고 지움. 저장소는 가짜
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, MediaUploadIntegrationTest.FakeStorageConfig.class})
class MediaDeleteConcurrencyIntegrationTest {

    private static final int ROUNDS = 30;

    @Autowired
    MediaDeleteUseCase mediaDeleteUseCase;

    @Autowired
    FeedUseCase feedUseCase;

    @Autowired
    JdbcTemplate jdbc;

    private final List<Long> createdUsers = new ArrayList<>();

    @AfterEach
    void cleanUp() {
        // 게시물 → 사진 기록 → 회원 순서 (feed_photos는 게시물과 함께 지워지고, 사진 FK는 RESTRICT라 게시물을 먼저 지움)
        for (Long userId : createdUsers) {
            jdbc.update("DELETE FROM feeds WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM media_files WHERE user_id = ?", userId);
            jdbc.update("DELETE FROM users WHERE id = ?", userId);
        }
    }

    @Test
    @DisplayName("삭제와 게시물 작성을 동시에 30번 보내도 매번 둘 중 하나만 성공하고, 지운 사진을 가리키는 게시물이 남지 않음")
    void deleteAndAttachAtTheSameTime() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                long me = insertUser();
                long photo = media(me);
                CyclicBarrier start = new CyclicBarrier(2);

                Future<Boolean> deleted = pool.submit(attempt(start, () -> mediaDeleteUseCase.delete(me, photo)));
                Future<Boolean> attached = pool.submit(attempt(start, () -> feedUseCase.createFeed(
                        new CreateFeedCommand(me, "동시 작성", Visibility.PUBLIC, List.of(photo), List.of()))));
                boolean deleteOk = deleted.get(10, TimeUnit.SECONDS);
                boolean attachOk = attached.get(10, TimeUnit.SECONDS);

                assertThat(deleteOk ^ attachOk).as("%d번째: 둘 중 하나만 성공 (삭제 %s, 작성 %s)", round, deleteOk, attachOk).isTrue();
                long photoRows = count("SELECT count(*) FROM media_files WHERE id = ?", photo);
                long links = count("SELECT count(*) FROM feed_photos WHERE media_file_id = ?", photo);
                if (deleteOk) {
                    assertThat(photoRows).as("%d번째: 삭제가 이기면 사진 기록이 없음", round).isZero();
                    assertThat(count("SELECT count(*) FROM feeds WHERE user_id = ?", me)).as("%d번째: 게시물도 없음", round).isZero();
                } else {
                    assertThat(photoRows).as("%d번째: 작성이 이기면 사진 기록이 남음", round).isEqualTo(1);
                    assertThat(links).as("%d번째: 게시물이 그 사진을 가리킴", round).isEqualTo(1);
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // 두 요청을 최대한 같은 순간에 시작하고, 업무 오류(404 · 409)면 실패로 셈
    private static Callable<Boolean> attempt(CyclicBarrier start, Runnable action) {
        return () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                action.run();
                return true;
            } catch (BusinessException expected) {
                return false;
            }
        };
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long media(long owner) {
        return jdbc.queryForObject("INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, 'u') RETURNING id",
                Long.class, owner, "feeds/" + UUID.randomUUID() + ".webp");
    }

    private long insertUser() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        createdUsers.add(id);
        return id;
    }
}
