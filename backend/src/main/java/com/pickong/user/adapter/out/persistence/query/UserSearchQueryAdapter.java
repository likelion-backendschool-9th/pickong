package com.pickong.user.adapter.out.persistence.query;

import com.pickong.user.application.dto.UserProfile;
import com.pickong.user.application.port.out.UserSearchPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 사용자 검색 SQL (#367). 아이디만 찾고, 프로필과 같은 기준(ACTIVE 회원만, 차단 사이 양방향 제외)을 씁니다.
 * user는 social에 의존할 수 없어 follows · user_blocks를 이 SQL로 읽습니다 (blueprint 6.1 · 6.2, 프로필과 같음).
 * <p>일치는 {@code LIKE} 대신 {@code strpos}로 봅니다. 아이디에 쓰는 밑줄({@code _})이 {@code LIKE}에서는 와일드카드라서입니다.
 * <p>인덱스는 걸지 않습니다. 속도 측정(#370) 뒤에 정합니다.
 */
@Repository
public class UserSearchQueryAdapter implements UserSearchPort {

    /**
     * 순위: 완전 일치(0) &gt; 앞부분 일치(1) &gt; 포함(2), 같으면 아이디 오름차순.
     * 아이디는 영문 소문자 · 숫자 · {@code _} · {@code .}뿐이라 로케일과 관계없이 같은 순서가 되도록 {@code "C"} 정렬을 씁니다.
     * 차단해서 빠진 회원 말고는 팔로우가 남아 있을 수 있으므로 팔로우 여부는 매번 읽습니다(본인이면 false).
     */
    private static final String SEARCH = """
            WITH input AS (
                SELECT CAST(? AS bigint) AS viewer_id, CAST(? AS text) AS q
            )
            SELECT u.id, u.public_id, u.username, u.display_name, u.profile_image_url, u.bio, u.region,
                   u.feed_count, u.follower_count, u.following_count,
                   EXISTS (SELECT 1 FROM follows f
                            WHERE f.follower_id = i.viewer_id AND f.followee_id = u.id) AS following,
                   u.id = i.viewer_id AS me
              FROM users u
             CROSS JOIN input i
             WHERE u.status = 'ACTIVE'
               AND strpos(lower(u.username), i.q) > 0
               AND NOT EXISTS (SELECT 1 FROM user_blocks b
                                WHERE (b.blocker_id = i.viewer_id AND b.blocked_id = u.id)
                                   OR (b.blocker_id = u.id AND b.blocked_id = i.viewer_id))
             ORDER BY
               CASE
                 WHEN lower(u.username) = i.q THEN 0
                 WHEN strpos(lower(u.username), i.q) = 1 THEN 1
                 ELSE 2
               END,
               lower(u.username) COLLATE "C",
               u.id
             LIMIT ?
            """;

    private final JdbcTemplate jdbc;

    public UserSearchQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<UserProfile> search(long viewerId, String query, int limit) {
        return jdbc.query(SEARCH, (rs, rowNum) -> toProfile(rs), viewerId, query, limit);
    }

    // 차단 사이는 결과에서 빠지므로 blocked는 늘 false
    private static UserProfile toProfile(ResultSet rs) throws SQLException {
        boolean me = rs.getBoolean("me");
        return new UserProfile(
                rs.getObject("public_id", UUID.class),
                rs.getString("username"),
                rs.getString("display_name"),
                rs.getString("profile_image_url"),
                rs.getString("bio"),
                rs.getString("region"),
                rs.getLong("feed_count"),
                rs.getLong("follower_count"),
                rs.getLong("following_count"),
                me,
                !me && rs.getBoolean("following"),
                false);
    }
}
