package com.pickong.notification.adapter.out.persistence.query;

import com.pickong.notification.application.dto.PushTarget;
import com.pickong.notification.application.port.out.PushTargetQueryPort;
import java.util.Collection;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 푸시를 보낼 기기. 받는 회원의 상태는 users(user)를 읽기만 합니다 (blueprint 6.1, NotificationQueryAdapter와 같음).
 * 탈퇴 유예 · 정지 중인 회원에게는 보내지 않습니다.
 */
@Component
public class PushTargetQueryAdapter implements PushTargetQueryPort {

    private final NamedParameterJdbcTemplate jdbc;

    public PushTargetQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<PushTarget> findTargets(Collection<Long> userIds) {
        if (userIds.isEmpty()) {
            return List.of();
        }
        return jdbc.query("""
                        SELECT d.id, d.user_id, d.device_token
                          FROM user_devices d
                          JOIN users u ON u.id = d.user_id
                         WHERE d.user_id IN (:userIds) AND d.push_enabled AND u.status = 'ACTIVE'
                         ORDER BY d.id
                        """, new MapSqlParameterSource("userIds", userIds),
                (rs, row) -> new PushTarget(rs.getLong("id"), rs.getLong("user_id"), rs.getString("device_token")));
    }
}
