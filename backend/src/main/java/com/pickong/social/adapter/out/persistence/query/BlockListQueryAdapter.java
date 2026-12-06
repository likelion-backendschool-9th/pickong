package com.pickong.social.adapter.out.persistence.query;

import com.pickong.social.application.dto.BlockedUser;
import com.pickong.social.application.port.out.BlockListQueryPort;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 차단 목록 SQL. user_blocks(social) + users(user) 테이블을 읽음
 * blueprint 6.1: 다른 모듈 테이블은 adapter/out/persistence/query/ 의 SQL로만 읽고 JPA 엔티티는 쓰지 않음
 */
@Repository
public class BlockListQueryAdapter implements BlockListQueryPort {

    // 탈퇴한 회원도 목록에 남김 (차단을 풀 수 있어야 해서). 정렬은 차단 id 역순 = 최근 차단순, cursor는 그 id
    // cursor가 null이면 첫 페이지 (null은 타입을 알 수 없어 BIGINT로 지정)
    private static final String BLOCKED_USERS_SQL = """
            SELECT b.id AS block_id, b.created_at,
                   u.public_id::text AS public_id, u.username, u.display_name, u.profile_image_url
            FROM user_blocks b
            JOIN users u ON u.id = b.blocked_id
            WHERE b.blocker_id = :blockerId
              AND (CAST(:cursor AS BIGINT) IS NULL OR b.id < :cursor)
            ORDER BY b.id DESC
            LIMIT :size
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public BlockListQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<BlockedUser> findBlockedUsers(Long blockerId, Long cursor, int size) {
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("blockerId", blockerId)
                .addValue("cursor", cursor)
                .addValue("size", size);
        return jdbc.query(BLOCKED_USERS_SQL, params, (rs, rowNum) -> new BlockedUser(
                rs.getLong("block_id"),
                rs.getString("public_id"),
                rs.getString("username"),
                rs.getString("display_name"),
                rs.getString("profile_image_url"),
                rs.getObject("created_at", OffsetDateTime.class)));
    }
}
