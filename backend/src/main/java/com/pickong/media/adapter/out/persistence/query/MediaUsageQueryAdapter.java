package com.pickong.media.adapter.out.persistence.query;

import com.pickong.media.application.port.out.MediaUsageQueryPort;
import com.pickong.media.application.port.out.OrphanMediaQueryPort;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 사진 사용 여부 SQL. feed_photos(feed) · saved_place_photos(savedplace) · collections(collection) · report_media · reports(moderation) 테이블을 읽기만 함
 * blueprint 6.1: 다른 모듈 테이블은 adapter/out/persistence/query/ 의 SQL로만 읽고 JPA 엔티티는 쓰지 않음
 */
@Repository
public class MediaUsageQueryAdapter implements MediaUsageQueryPort, OrphanMediaQueryPort {

    // uk_feed_photos_media_file(media_file_id) 인덱스를 그대로 씀 (V25)
    private static final String ATTACHED_TO_FEED_SQL =
            "SELECT EXISTS (SELECT 1 FROM feed_photos WHERE media_file_id = ?)";
    // uk_saved_place_photos_media(media_id) 인덱스를 그대로 씀 (V48)
    private static final String ATTACHED_TO_SAVED_PLACE_SQL =
            "SELECT EXISTS (SELECT 1 FROM saved_place_photos WHERE media_id = ?)";

    // 컬렉션 표지 (V52 cover_media_id, 인덱스 없음. 컬렉션 수가 적고 정리 스케줄러에서만 씀)
    private static final String COLLECTION_COVER_SQL =
            "SELECT EXISTS (SELECT 1 FROM collections WHERE cover_media_id = ?)";

    // 처리 대기 신고의 증거 사진 (#362). ix_report_media_media_file(media_file_id) 인덱스 사용 (V56)
    // 보관은 신고 접수 후 90일까지: 처리되지 않은 신고가 쌓여도 사진이 영원히 남지 않게 함 (개인정보 보관 기간과 같게)
    private static final String PENDING_REPORT_EVIDENCE_SQL = """
            SELECT EXISTS (SELECT 1 FROM report_media rm JOIN reports r ON r.id = rm.report_id
                            WHERE rm.media_file_id = ? AND r.status = 'PENDING'
                              AND r.created_at > now() - interval '90 days')
            """;

    // 정리 스케줄러(#307): 연결 없는 저장 장소 사진. uk_saved_place_photos_media(media_id) 인덱스로 연결 여부를 확인
    private static final String ORPHAN_SAVED_PLACE_SQL = """
            SELECT mf.id
              FROM media_files mf
             WHERE mf.purpose = 'SAVED_PLACE'
               AND mf.created_at < ?
               AND mf.id > ?
               AND NOT EXISTS (SELECT 1 FROM saved_place_photos sp WHERE sp.media_id = mf.id)
             ORDER BY mf.id
             LIMIT ?
            """;

    // 정리 스케줄러(#171): 연결 없는 게시물 사진. uk_feed_photos_media_file(media_file_id) 인덱스로 연결 여부를 확인 (V25)
    // 컬렉션 표지로 쓰이는 사진도 뺌 (cover_media_id는 NO ACTION FK라 지우면 파일만 사라지고 기록 삭제가 실패함)
    // 처리 대기 신고의 증거 사진도 뺌 (#362, 작성자가 게시물을 지워도 관리자가 확인할 때까지 보존)
    private static final String ORPHAN_FEED_SQL = """
            SELECT mf.id
              FROM media_files mf
             WHERE mf.purpose = 'FEED'
               AND mf.created_at < ?
               AND mf.id > ?
               AND NOT EXISTS (SELECT 1 FROM feed_photos fp WHERE fp.media_file_id = mf.id)
               AND NOT EXISTS (SELECT 1 FROM collections c WHERE c.cover_media_id = mf.id)
               AND NOT EXISTS (SELECT 1 FROM report_media rm JOIN reports r ON r.id = rm.report_id
                                WHERE rm.media_file_id = mf.id AND r.status = 'PENDING'
                              AND r.created_at > now() - interval '90 days')
             ORDER BY mf.id
             LIMIT ?
            """;

    private final JdbcTemplate jdbc;

    public MediaUsageQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isAttachedToFeed(long mediaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(ATTACHED_TO_FEED_SQL, Boolean.class, mediaId));
    }

    @Override
    public boolean isAttachedToSavedPlace(long mediaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(ATTACHED_TO_SAVED_PLACE_SQL, Boolean.class, mediaId));
    }

    @Override
    public boolean isCollectionCover(long mediaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(COLLECTION_COVER_SQL, Boolean.class, mediaId));
    }

    @Override
    public boolean isPendingReportEvidence(long mediaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(PENDING_REPORT_EVIDENCE_SQL, Boolean.class, mediaId));
    }

    @Override
    public List<Long> findOrphanSavedPlaceMediaIds(OffsetDateTime createdBefore, long afterId, int limit) {
        return jdbc.queryForList(ORPHAN_SAVED_PLACE_SQL, Long.class, createdBefore, afterId, limit);
    }

    @Override
    public List<Long> findOrphanFeedMediaIds(OffsetDateTime createdBefore, long afterId, int limit) {
        return jdbc.queryForList(ORPHAN_FEED_SQL, Long.class, createdBefore, afterId, limit);
    }
}
