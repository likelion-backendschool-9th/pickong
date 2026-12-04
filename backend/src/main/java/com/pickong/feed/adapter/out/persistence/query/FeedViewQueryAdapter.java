package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.dto.FeedAuthor;
import com.pickong.feed.application.dto.FeedPhotoRef;
import com.pickong.feed.application.dto.FeedViewNote;
import com.pickong.feed.application.dto.FeedViewPlace;
import com.pickong.feed.application.port.out.FeedViewQueryPort;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 화면용 게시물 정보를 읽는 SQL. users(user) · media_files(media) · places(place) 테이블을 읽음
 * blueprint 6.1: 다른 모듈 테이블은 adapter/out/persistence/query/ 의 SQL로만 읽고 JPA 엔티티는 쓰지 않음
 * 모든 메서드는 id 목록을 IN으로 받아 종류별로 한 번만 조회함 (목록에서 게시물마다 쿼리가 나가지 않게)
 */
@Repository
public class FeedViewQueryAdapter implements FeedViewQueryPort {

    private static final String AUTHORS_SQL = """
            SELECT u.id, u.public_id::text AS public_id, u.username, u.display_name, u.profile_image_url, u.region, u.status
            FROM users u
            WHERE u.id IN (:ids)
            """;

    // 확인(confirm)이 끝나 공개 주소가 저장된 사진만 (UPLOADED, 서버 처리 후 PROCESSED). 업로드 중(PENDING) · 실패(FAILED) 사진은 깨진 이미지로 보이므로 뺌
    // 사진별 장소(#214)는 게시물 장소와 같은 기준으로 보여 줌: 삭제된 장소만 뺌 (null)
    // 게시물에 올린 장소는 게시물의 공개 범위를 따름(#312). 장소 자체는 비공개(내 장소)여도, 이 쿼리는 이미 볼 수 있다고 확인된
    // 게시물만 받으므로 장소의 visibility는 보지 않음. 게시물을 볼 수 없으면 게시물째로 안 보임
    private static final String PHOTOS_SQL = """
            SELECT fp.feed_id, mf.storage_key, p.public_id::text AS place_public_id, fp.sort_order, fp.caption, fp.media_file_id
            FROM feed_photos fp
            JOIN media_files mf ON mf.id = fp.media_file_id
            LEFT JOIN places p ON p.id = fp.place_id
                 AND p.deleted_at IS NULL
            WHERE fp.feed_id IN (:ids)
              AND mf.status IN ('UPLOADED', 'PROCESSED')
              AND mf.storage_key IS NOT NULL
            ORDER BY fp.feed_id, fp.sort_order, fp.id
            """;

    // 텍스트 (#308). 장소는 사진별 장소와 같은 기준(#312): 삭제된 장소만 뺌. 게시물에 올린 장소는 게시물의 공개 범위를 따름
    private static final String NOTES_SQL = """
            SELECT fn.feed_id, fn.sort_order, fn.content, p.public_id::text AS place_public_id
            FROM feed_notes fn
            LEFT JOIN places p ON p.id = fn.place_id
                 AND p.deleted_at IS NULL
            WHERE fn.feed_id IN (:ids)
            ORDER BY fn.feed_id, fn.sort_order
            """;

    // 삭제된 장소만 뺌. 게시물에 올린 장소는 게시물의 공개 범위를 따라 비공개(내 장소)여도 보여 줌 (#312, 사진별 장소와 같은 기준)
    private static final String PLACES_SQL = """
            SELECT fpl.feed_id,
                   p.public_id::text AS public_id, p.name, p.address, p.region,
                   ST_Y(p.location::geometry) AS lat, ST_X(p.location::geometry) AS lng,
                   p.category, p.source_type, p.visibility, p.description
            FROM feed_places fpl
            JOIN places p ON p.id = fpl.place_id
            WHERE fpl.feed_id IN (:ids)
              AND p.deleted_at IS NULL
            ORDER BY fpl.feed_id, fpl.id
            """;

    // 삭제를 뺀 댓글과 답글. 숨긴 댓글은 목록에 자리가 남아 함께 셈 (#233). ix_comments_feed_id(feed_id, id) 인덱스(V27)로 페이지마다 한 번 셈
    private static final String COMMENT_COUNTS_SQL = """
            SELECT c.feed_id, count(*) AS cnt
            FROM comments c
            WHERE c.feed_id IN (:ids)
              AND c.deleted_at IS NULL
            GROUP BY c.feed_id
            """;

    private static final String LIKED_SQL =
            "SELECT feed_id FROM feed_likes WHERE user_id = :viewerId AND feed_id IN (:ids)";

    private static final String BOOKMARKED_SQL =
            "SELECT feed_id FROM feed_bookmarks WHERE user_id = :viewerId AND feed_id IN (:ids)";

    private final NamedParameterJdbcTemplate jdbc;

    public FeedViewQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<Long, FeedAuthor> findAuthors(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, FeedAuthor> authors = new HashMap<>();
        jdbc.query(AUTHORS_SQL, new MapSqlParameterSource("ids", userIds), rs -> {
            if (rs.getString("status").startsWith("WITHDRAWN")) {
                // 탈퇴 유예(WITHDRAWN_PENDING)와 탈퇴(WITHDRAWN) 모두 (#103)
                authors.put(rs.getLong("id"), FeedAuthor.withdrawn());
                return;
            }
            authors.put(rs.getLong("id"), new FeedAuthor(
                    rs.getString("public_id"),
                    rs.getString("username"),
                    rs.getString("display_name"),
                    rs.getString("profile_image_url"),
                    rs.getString("region")));
        });
        return authors;
    }

    @Override
    public Map<Long, List<FeedPhotoRef>> findPhotos(Collection<Long> feedIds, Long viewerId) {
        if (feedIds.isEmpty()) {
            return Map.of();
        }
        // ORDER BY로 정렬된 순서를 그대로 지키려고 게시물별 목록에 차례로 담음
        Map<Long, List<FeedPhotoRef>> photos = new LinkedHashMap<>();
        MapSqlParameterSource params = new MapSqlParameterSource("ids", feedIds).addValue("viewerId", viewerId);
        jdbc.query(PHOTOS_SQL, params, rs -> {
            photos.computeIfAbsent(rs.getLong("feed_id"), id -> new ArrayList<>())
                    .add(new FeedPhotoRef(rs.getString("storage_key"), rs.getString("place_public_id"),
                            rs.getInt("sort_order"), rs.getString("caption"), rs.getLong("media_file_id")));
        });
        return photos;
    }

    @Override
    public Map<Long, List<FeedViewNote>> findNotes(Collection<Long> feedIds, Long viewerId) {
        if (feedIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<FeedViewNote>> notes = new LinkedHashMap<>();
        MapSqlParameterSource params = new MapSqlParameterSource("ids", feedIds).addValue("viewerId", viewerId);
        jdbc.query(NOTES_SQL, params, rs -> {
            notes.computeIfAbsent(rs.getLong("feed_id"), id -> new ArrayList<>())
                    .add(new FeedViewNote(rs.getInt("sort_order"), rs.getString("place_public_id"), rs.getString("content")));
        });
        return notes;
    }

    @Override
    public Map<Long, List<FeedViewPlace>> findPlaces(Collection<Long> feedIds, Long viewerId) {
        if (feedIds.isEmpty()) {
            return Map.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource("ids", feedIds).addValue("viewerId", viewerId);
        Map<Long, List<FeedViewPlace>> places = new LinkedHashMap<>();
        jdbc.query(PLACES_SQL, params, rs -> {
            places.computeIfAbsent(rs.getLong("feed_id"), id -> new ArrayList<>()).add(new FeedViewPlace(
                    rs.getString("public_id"),
                    rs.getString("name"),
                    rs.getString("address"),
                    rs.getString("region"),
                    rs.getDouble("lat"),
                    rs.getDouble("lng"),
                    rs.getString("category"),
                    rs.getString("source_type"),
                    rs.getString("visibility"),
                    rs.getString("description")));
        });
        return places;
    }

    @Override
    public Map<Long, Long> findCommentCounts(Collection<Long> feedIds) {
        if (feedIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        jdbc.query(COMMENT_COUNTS_SQL, new MapSqlParameterSource("ids", feedIds),
                rs -> { counts.put(rs.getLong("feed_id"), rs.getLong("cnt")); });
        return counts;
    }

    @Override
    public Set<Long> findLikedFeedIds(long viewerId, Collection<Long> feedIds) {
        return findFeedIds(LIKED_SQL, viewerId, feedIds);
    }

    @Override
    public Set<Long> findBookmarkedFeedIds(long viewerId, Collection<Long> feedIds) {
        return findFeedIds(BOOKMARKED_SQL, viewerId, feedIds);
    }

    private Set<Long> findFeedIds(String sql, long viewerId, Collection<Long> feedIds) {
        if (feedIds.isEmpty()) {
            return Set.of();
        }
        MapSqlParameterSource params = new MapSqlParameterSource("ids", feedIds).addValue("viewerId", viewerId);
        return new HashSet<>(jdbc.queryForList(sql, params, Long.class));
    }
}
