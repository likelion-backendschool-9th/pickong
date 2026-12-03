package com.pickong.feed.adapter.out.persistence.query;

import com.pickong.feed.application.port.out.FeedAuthorStatusQueryPort;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 게시물 작성자 상태 (#103). users는 user 모듈 테이블이지만 query/ 아래 읽기 전용 SQL이라 허용 (blueprint 6.1).
 * 상태 값은 V16의 ck_users_status (ACTIVE, SUSPENDED, BANNED, WITHDRAWN_PENDING, WITHDRAWN)
 */
@Repository
public class FeedAuthorStatusQueryAdapter implements FeedAuthorStatusQueryPort {

    private static final String INACTIVE_AMONG_SQL =
            "SELECT id FROM users WHERE id IN (:userIds) AND status <> 'ACTIVE'";

    // 익명화 때 게시물을 지우는 작업(#103 PR C)이 들어오면 WITHDRAWN은 빼서 목록이 탈퇴 회원 수만큼 커지지 않게 함
    private static final String HIDDEN_AUTHORS_SQL = "SELECT id FROM users WHERE status <> 'ACTIVE'";

    private final NamedParameterJdbcTemplate jdbc;

    public FeedAuthorStatusQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<Long> inactiveAmong(Collection<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) {
            return Set.of();
        }
        List<Long> found = jdbc.queryForList(INACTIVE_AMONG_SQL,
                new MapSqlParameterSource("userIds", Set.copyOf(userIds)), Long.class);
        return new HashSet<>(found);
    }

    @Override
    public Set<Long> hiddenAuthorIds() {
        return new HashSet<>(jdbc.getJdbcTemplate().queryForList(HIDDEN_AUTHORS_SQL, Long.class));
    }
}
