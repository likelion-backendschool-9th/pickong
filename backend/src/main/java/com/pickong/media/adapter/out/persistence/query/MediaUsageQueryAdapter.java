package com.pickong.media.adapter.out.persistence.query;

import com.pickong.media.application.port.out.MediaUsageQueryPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 사진 사용 여부 SQL. feed_photos(feed) · saved_place_photos(savedplace) 테이블을 읽기만 함
 * blueprint 6.1: 다른 모듈 테이블은 adapter/out/persistence/query/ 의 SQL로만 읽고 JPA 엔티티는 쓰지 않음
 */
@Repository
public class MediaUsageQueryAdapter implements MediaUsageQueryPort {

    // uk_feed_photos_media_file(media_file_id) 인덱스를 그대로 씀 (V25)
    private static final String ATTACHED_TO_FEED_SQL =
            "SELECT EXISTS (SELECT 1 FROM feed_photos WHERE media_file_id = ?)";
    // uk_saved_place_photos_media(media_id) 인덱스를 그대로 씀 (V43)
    private static final String ATTACHED_TO_SAVED_PLACE_SQL =
            "SELECT EXISTS (SELECT 1 FROM saved_place_photos WHERE media_id = ?)";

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
}
