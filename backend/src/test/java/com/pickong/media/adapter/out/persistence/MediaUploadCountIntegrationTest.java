package com.pickong.media.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.media.application.port.out.MediaPersistencePort;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 업로드 발급 횟수를 세는 쿼리와 잠금을 실제 DB로 확인함 (#354) */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MediaUploadCountIntegrationTest {

    @Autowired
    MediaPersistencePort media;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("기간 안에 만든 내 사진 기록만 셈. 지난 기록과 남의 기록은 빠짐")
    void countsOnlyMineWithinWindow() {
        long me = insertUser();
        long other = insertUser();
        insertMedia(me, 1);
        insertMedia(me, 5);
        insertMedia(me, 60);
        insertMedia(other, 1);

        media.lockUploadsOf(me);

        assertThat(media.countIssuedSince(me, OffsetDateTime.now().minusMinutes(10))).isEqualTo(2);
        assertThat(media.countIssuedSince(me, OffsetDateTime.now().minusHours(24))).isEqualTo(3);
    }

    private void insertMedia(long userId, int minutesAgo) {
        jdbc.update("INSERT INTO media_files (user_id, storage_key, created_at) VALUES (?, ?, ?)",
                userId, "feeds/" + UUID.randomUUID() + ".jpg", OffsetDateTime.now().minusMinutes(minutesAgo));
    }

    private long insertUser() {
        String username = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }
}
