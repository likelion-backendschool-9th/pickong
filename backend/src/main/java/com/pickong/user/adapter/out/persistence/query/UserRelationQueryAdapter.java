package com.pickong.user.adapter.out.persistence.query;

import com.pickong.user.application.dto.ProfileBlock;
import com.pickong.user.application.port.out.UserRelationQueryPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 프로필용 관계 조회 SQL. follows · user_blocks(social) 테이블을 읽기만 함
 * blueprint 6.1: 다른 모듈 테이블은 adapter/out/persistence/query/ 의 SQL로만 읽고 JPA 엔티티는 쓰지 않음
 */
@Repository
public class UserRelationQueryAdapter implements UserRelationQueryPort {

    // uk_follows_follower_followee(follower_id, followee_id) 인덱스를 그대로 씀
    private static final String IS_FOLLOWING_SQL =
            "SELECT EXISTS (SELECT 1 FROM follows WHERE follower_id = ? AND followee_id = ?)";

    // uk_user_blocks_blocker_blocked(blocker_id, blocked_id) 인덱스로 양쪽 방향을 한 번에 봄
    private static final String BLOCK_BETWEEN_SQL = """
            SELECT EXISTS (SELECT 1 FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?) AS blocking,
                   EXISTS (SELECT 1 FROM user_blocks WHERE blocker_id = ? AND blocked_id = ?) AS blocked_by
            """;

    private final JdbcTemplate jdbc;

    public UserRelationQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isFollowing(long viewerId, long targetId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(IS_FOLLOWING_SQL, Boolean.class, viewerId, targetId));
    }

    @Override
    public ProfileBlock blockBetween(long viewerId, long targetId) {
        return jdbc.queryForObject(BLOCK_BETWEEN_SQL,
                (rs, rowNum) -> new ProfileBlock(rs.getBoolean("blocking"), rs.getBoolean("blocked_by")),
                viewerId, targetId, targetId, viewerId);
    }
}
