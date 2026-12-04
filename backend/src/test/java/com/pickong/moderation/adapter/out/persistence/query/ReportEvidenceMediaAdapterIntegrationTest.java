package com.pickong.moderation.adapter.out.persistence.query;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.moderation.application.dto.ReportEvidenceKey;
import com.pickong.moderation.application.port.out.ReportEvidenceMediaPort;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 신고 증거 사진 storage key 조회 (#362): report_media(moderation)와 media_files(media)를 실제 DB로 확인 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class ReportEvidenceMediaAdapterIntegrationTest {

    @Autowired
    ReportEvidenceMediaPort evidence;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    // 같은 신고자 · 대상의 대기 신고는 하나만 (ux_reports_pending_reporter_target) → 신고마다 대상 id를 바꿈
    private long nextTarget = 1;

    @BeforeEach
    void setUp() {
        String username = "r" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    @Test
    @DisplayName("신고별로 스냅샷 순서대로 읽고, 확인 끝난 사진만 담으며, 사진 없는 신고는 맵에 없음")
    void readsKeysInSnapshotOrder() {
        long withPhotos = report();
        long withoutPhotos = report();
        String first = "feeds/" + UUID.randomUUID() + ".webp";
        String second = "feeds/" + UUID.randomUUID() + ".webp";
        long a = media(first, "UPLOADED");
        long b = media(second, "PROCESSED");
        long pending = media("feeds/" + UUID.randomUUID() + ".webp", "PENDING");
        jdbc.update("INSERT INTO report_media (report_id, media_file_id, sort_order) VALUES (?, ?, 2), (?, ?, 1), (?, ?, 3)",
                withPhotos, a, withPhotos, b, withPhotos, pending);

        Map<Long, List<ReportEvidenceKey>> keys = evidence.findStorageKeys(List.of(withPhotos, withoutPhotos));

        assertThat(keys).containsOnlyKeys(withPhotos);
        assertThat(keys.get(withPhotos)).containsExactly(
                new ReportEvidenceKey(second, 1), new ReportEvidenceKey(first, 2));
    }

    @Test
    @DisplayName("사진이 정리돼 지워지면 연결도 CASCADE로 지워져 목록에서 빠짐, 빈 목록은 조회하지 않음")
    void deletedPhotoDropsOut() {
        long report = report();
        long photo = media("feeds/" + UUID.randomUUID() + ".webp", "UPLOADED");
        jdbc.update("INSERT INTO report_media (report_id, media_file_id, sort_order) VALUES (?, ?, 1)", report, photo);

        jdbc.update("DELETE FROM media_files WHERE id = ?", photo);

        assertThat(evidence.findStorageKeys(List.of(report))).isEmpty();
        assertThat(evidence.findStorageKeys(List.of())).isEmpty();
    }

    private long report() {
        return jdbc.queryForObject("""
                INSERT INTO reports (reporter_id, target_type, target_id, reason, snapshot) VALUES (?, 'FEED', ?, 'ABUSE', '증거')
                RETURNING id
                """, Long.class, me, nextTarget++);
    }

    private long media(String key, String status) {
        return jdbc.queryForObject(
                "INSERT INTO media_files (user_id, status, storage_key, purpose) VALUES (?, ?, ?, 'FEED') RETURNING id",
                Long.class, me, status, key);
    }
}
