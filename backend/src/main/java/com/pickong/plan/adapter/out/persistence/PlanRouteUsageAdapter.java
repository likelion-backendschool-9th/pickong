package com.pickong.plan.adapter.out.persistence;

import com.pickong.plan.application.port.out.PlanRouteUsagePort;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** plan_route_walking_uses (#416). 회원별 트랜잭션 잠금으로 동시 요청이 하루 제한을 넘지 못하게 합니다(#354와 같은 방식). */
@Component
public class PlanRouteUsageAdapter implements PlanRouteUsagePort {

    private final JdbcTemplate jdbc;

    public PlanRouteUsageAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** 잠금 · 지난 이력 정리 · 세기 · 남기기를 한 트랜잭션에서. 키는 다른 기능의 잠금과 겹치지 않게 'plan-route-walking:' + 회원 id */
    @Override
    @Transactional
    public boolean tryUse(long userId, OffsetDateTime since, OffsetDateTime now, int limit) {
        jdbc.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?, 0))", "plan-route-walking:" + userId);
        jdbc.update("DELETE FROM plan_route_walking_uses WHERE user_id = ? AND used_at < ?", userId, since);
        Integer used = jdbc.queryForObject("SELECT count(*) FROM plan_route_walking_uses WHERE user_id = ? AND used_at >= ?",
                Integer.class, userId, since);
        if (used != null && used >= limit) {
            return false;
        }
        jdbc.update("INSERT INTO plan_route_walking_uses (user_id, used_at) VALUES (?, ?)", userId, now);
        return true;
    }

    @Override
    public void cancel(long userId, OffsetDateTime usedAt) {
        jdbc.update("""
                DELETE FROM plan_route_walking_uses
                 WHERE id = (SELECT id FROM plan_route_walking_uses WHERE user_id = ? AND used_at = ? ORDER BY id DESC LIMIT 1)
                """, userId, usedAt);
    }

    @Override
    public void deleteAllOf(long userId) {
        jdbc.update("DELETE FROM plan_route_walking_uses WHERE user_id = ?", userId);
    }
}
