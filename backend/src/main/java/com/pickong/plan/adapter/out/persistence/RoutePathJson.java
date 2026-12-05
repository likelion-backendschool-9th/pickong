package com.pickong.plan.adapter.out.persistence;

import com.pickong.common.domain.GeoPoint;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** plan_route_legs.path(jsonb `[[위도, 경도], ...]`) ↔ 좌표. 저장 어댑터와 조회 어댑터가 함께 씁니다 (#418) */
public final class RoutePathJson {

    private RoutePathJson() {
    }

    public static String write(JsonMapper json, List<GeoPoint> path) {
        return json.writeValueAsString(path.stream().map(p -> new double[] {p.latitude(), p.longitude()}).toList());
    }

    public static List<GeoPoint> read(JsonMapper json, String value) {
        List<GeoPoint> points = new ArrayList<>();
        for (JsonNode point : json.readTree(value)) {
            points.add(new GeoPoint(point.path(0).asDouble(), point.path(1).asDouble()));
        }
        return points;
    }
}
