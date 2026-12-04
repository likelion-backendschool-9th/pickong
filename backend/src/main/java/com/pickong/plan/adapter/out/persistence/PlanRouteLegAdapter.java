package com.pickong.plan.adapter.out.persistence;

import com.pickong.common.domain.GeoPoint;
import com.pickong.plan.application.dto.SavedRouteLeg;
import com.pickong.plan.application.port.out.PlanRouteLegPort;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** plan_route_legs (#418). 쌍은 작은 항목 id → 큰 항목 id 방향으로 한 번만 둡니다. */
@Component
public class PlanRouteLegAdapter implements PlanRouteLegPort {

    private final JdbcTemplate jdbc;
    private final JsonMapper json;

    public PlanRouteLegAdapter(JdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void sync(long planId, List<Long> consecutive, List<SavedRouteLeg> walked, OffsetDateTime expiresAt,
            OffsetDateTime now) {
        List<long[]> keep = new ArrayList<>();
        for (int i = 1; i < consecutive.size(); i++) {
            keep.add(ordered(consecutive.get(i - 1), consecutive.get(i)));
        }
        List<Object[]> rows = jdbc.query("SELECT from_item_id, to_item_id, expires_at FROM plan_route_legs WHERE plan_id = ?",
                (rs, rowNum) -> new Object[] {rs.getLong(1), rs.getLong(2), rs.getObject(3, OffsetDateTime.class)}, planId);
        for (Object[] row : rows) {
            long from = (long) row[0];
            long to = (long) row[1];
            boolean stillConsecutive = keep.stream().anyMatch(pair -> pair[0] == from && pair[1] == to);
            if (!stillConsecutive || !((OffsetDateTime) row[2]).isAfter(now)) {
                jdbc.update("DELETE FROM plan_route_legs WHERE plan_id = ? AND from_item_id = ? AND to_item_id = ?", planId, from, to);
            }
        }
        for (SavedRouteLeg leg : walked) {
            SavedRouteLeg stored = leg.fromItemId() < leg.toItemId() ? leg : leg.reversed();
            jdbc.update("""
                    INSERT INTO plan_route_legs (plan_id, from_item_id, to_item_id, minutes, meters, path, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?::jsonb, ?)
                    ON CONFLICT (plan_id, from_item_id, to_item_id)
                    DO UPDATE SET minutes = EXCLUDED.minutes, meters = EXCLUDED.meters, path = EXCLUDED.path,
                                  expires_at = EXCLUDED.expires_at
                    """, planId, stored.fromItemId(), stored.toItemId(), stored.minutes(), stored.meters(),
                    json.writeValueAsString(stored.path().stream().map(p -> new double[] {p.latitude(), p.longitude()}).toList()),
                    expiresAt);
        }
    }

    /** jsonb [[위도, 경도], ...] → 좌표 */
    public static List<GeoPoint> path(JsonMapper json, String value) {
        List<GeoPoint> points = new ArrayList<>();
        for (var point : json.readTree(value)) {
            points.add(new GeoPoint(point.path(0).asDouble(), point.path(1).asDouble()));
        }
        return points;
    }

    private static long[] ordered(long a, long b) {
        return a < b ? new long[] {a, b} : new long[] {b, a};
    }
}
