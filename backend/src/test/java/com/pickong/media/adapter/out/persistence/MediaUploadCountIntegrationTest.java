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

/** 업로드 발급 이력 쿼리와 잠금을 실제 DB로 확인함 (#354) */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MediaUploadCountIntegrationTest {

    @Autowired
    MediaPersistencePort media;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("기간 안의 내 발급 이력만 셈. 지난 이력과 남의 이력은 빠지고, 오래된 이력은 지울 수 있음")
    void countsOnlyMineWithinWindow() {
        long me = insertUser();
        long other = insertUser();
        OffsetDateTime now = OffsetDateTime.now();

        media.lockUploadsOf(me);
        media.recordIssue(me, now.minusMinutes(1));
        media.recordIssue(me, now.minusMinutes(5));
        media.recordIssue(me, now.minusHours(1));
        media.recordIssue(me, now.minusHours(25));
        media.recordIssue(other, now.minusMinutes(1));

        assertThat(media.countIssuedSince(me, now.minusMinutes(10))).isEqualTo(2);
        assertThat(media.countIssuedSince(me, now.minusHours(24))).isEqualTo(3);

        media.forgetIssuesBefore(me, now.minusHours(24));
        assertThat(media.countIssuedSince(me, now.minusDays(30))).isEqualTo(3);
        assertThat(media.countIssuedSince(other, now.minusDays(30))).isEqualTo(1);
    }

    private long insertUser() {
        String username = "u" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }
}
