package com.pickong.social.adapter.out.persistence.query;

import com.pickong.social.application.dto.FollowUser;
import com.pickong.social.application.port.out.FollowListQueryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 팔로워 · 팔로잉 목록 SQL (#358). follows · user_blocks(social) + users(user)를 읽습니다.
 * blueprint 6.1: 다른 모듈 테이블은 adapter/out/persistence/query/ 의 SQL로만 읽고 JPA 엔티티는 쓰지 않음
 * <p>
 * 정상(ACTIVE)이 아닌 회원(탈퇴 중 · 정지)과 보는 사람과 차단 사이인 회원(어느 쪽이 차단했든)은 뺍니다.
 * 정렬은 팔로우 id 역순 = 최근 팔로우순입니다.
 */
@Repository
public class FollowListQueryAdapter implements FollowListQueryPort {

    /** %1$s: 목록에 나올 사람 쪽 컬럼, %2$s: 기준 회원 쪽 컬럼 */
    private static final String SQL = """
            SELECT u.public_id, u.username, u.display_name, u.profile_image_url, u.bio, u.region,
                   u.feed_count, u.follower_count, u.following_count,
                   EXISTS (SELECT 1 FROM follows vf WHERE vf.follower_id = :viewerId AND vf.followee_id = u.id) AS following,
                   u.id = :viewerId AS me
              FROM follows f
              JOIN users u ON u.id = f.%1$s
             WHERE f.%2$s = :targetId
               AND u.status = 'ACTIVE'
               AND NOT EXISTS (
                   SELECT 1 FROM user_blocks b
                    WHERE (b.blocker_id = :viewerId AND b.blocked_id = u.id)
                       OR (b.blocker_id = u.id AND b.blocked_id = :viewerId))
             ORDER BY f.id DESC
            """;

    private static final String FOLLOWERS = SQL.formatted("follower_id", "followee_id");
    private static final String FOLLOWING = SQL.formatted("followee_id", "follower_id");

    private final NamedParameterJdbcTemplate jdbc;

    public FollowListQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<FollowUser> findFollowers(long targetId, long viewerId) {
        return query(FOLLOWERS, targetId, viewerId);
    }

    @Override
    public List<FollowUser> findFollowing(long targetId, long viewerId) {
        return query(FOLLOWING, targetId, viewerId);
    }

    private List<FollowUser> query(String sql, long targetId, long viewerId) {
        var params = new MapSqlParameterSource("targetId", targetId).addValue("viewerId", viewerId);
        return jdbc.query(sql, params, (rs, rowNum) -> toUser(rs));
    }

    private static FollowUser toUser(ResultSet rs) throws SQLException {
        return new FollowUser(
                rs.getObject("public_id", UUID.class),
                rs.getString("username"),
                rs.getString("display_name"),
                rs.getString("profile_image_url"),
                rs.getString("bio"),
                rs.getString("region"),
                rs.getLong("feed_count"),
                rs.getLong("follower_count"),
                rs.getLong("following_count"),
                rs.getBoolean("following"),
                rs.getBoolean("me"));
    }
}
