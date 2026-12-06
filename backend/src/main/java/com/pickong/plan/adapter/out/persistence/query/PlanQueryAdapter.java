package com.pickong.plan.adapter.out.persistence.query;

import com.pickong.plan.adapter.out.persistence.RoutePathJson;
import com.pickong.plan.application.dto.PlanItemResult;
import com.pickong.plan.application.dto.PlanPlace;
import com.pickong.plan.application.dto.PlanResult;
import com.pickong.plan.application.dto.SavedRouteLeg;
import com.pickong.plan.application.port.out.PlanQueryPort;
import com.pickong.plan.domain.vo.PlanStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * 내 일정과 장소 표시 정보를 읽습니다. places는 읽기만 합니다 (backend_blueprint.md 6.1 조회 예외).
 * <p>장소는 삭제되지 않았고 공개이거나 내가 만든 것만 보여 줍니다. 넣을 때의 기준(PlaceLinkUseCase)과 같아서,
 * 넣은 뒤 삭제되거나 비공개가 된 남의 장소는 목록에서 빠집니다. 이때 화면이 장소 목록을 저장하면 그 항목은 일정에서도 빠집니다.
 */
@Component
public class PlanQueryAdapter implements PlanQueryPort {

    private static final String SELECT_PLANS = """
            SELECT p.id, p.public_id, p.title, p.plan_date, p.region, p.memo, p.status
              FROM plans p
             WHERE p.user_id = :userId
            """;

    private static final String SELECT_ITEMS = """
            SELECT i.plan_id, i.id, i.fixed_time, i.is_visited,
                   pl.public_id, pl.name, pl.address, pl.region,
                   ST_Y(pl.location::geometry) AS lat, ST_X(pl.location::geometry) AS lng,
                   pl.category, pl.source_type, pl.visibility, pl.description, pl.image_url
              FROM plan_items i
              JOIN places pl ON pl.id = i.place_id
                   AND pl.deleted_at IS NULL
                   AND (pl.visibility = 'PUBLIC' OR pl.owner_id = :userId)
             WHERE i.plan_id IN (:planIds)
             ORDER BY i.plan_id, i.sort_order, i.id
            """;

    /** SELECT_ITEMS의 장소 조건을 뒤집은 것: 지워졌거나, 공개가 아니고 내가 만든 장소도 아님 */
    private static final String SELECT_HIDDEN_ITEM_IDS = """
            SELECT i.id
              FROM plan_items i
              JOIN places pl ON pl.id = i.place_id
             WHERE i.plan_id = :planId
               AND (pl.deleted_at IS NOT NULL
                    OR (pl.visibility <> 'PUBLIC' AND (pl.owner_id IS NULL OR pl.owner_id <> :userId)))
            """;

    /** 저장한 실제 도보 구간 중 만료되지 않은 것 (#418) */
    private static final String SELECT_ROUTE_LEGS = """
            SELECT plan_id, from_item_id, to_item_id, minutes, meters, path::text AS path
              FROM plan_route_legs
             WHERE plan_id IN (:planIds) AND expires_at > now()
            """;

    private final NamedParameterJdbcTemplate jdbc;
    private final JsonMapper json;

    public PlanQueryAdapter(NamedParameterJdbcTemplate jdbc, JsonMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public List<PlanResult> findByUserId(long userId) {
        // 목록 화면은 경로를 쓰지 않아 저장 구간(경로 좌표)을 붙이지 않습니다.
        return withItems(userId, jdbc.query(SELECT_PLANS + " ORDER BY p.plan_date, p.id",
                new MapSqlParameterSource("userId", userId), (rs, rowNum) -> PlanRow.of(rs)), false);
    }

    @Override
    public Optional<PlanResult> findByUserIdAndPublicId(long userId, UUID publicId) {
        var params = new MapSqlParameterSource("userId", userId).addValue("publicId", publicId);
        List<PlanRow> rows = jdbc.query(SELECT_PLANS + " AND p.public_id = :publicId", params, (rs, rowNum) -> PlanRow.of(rs));
        return withItems(userId, rows, true).stream().findFirst();
    }

    private List<PlanResult> withItems(long userId, List<PlanRow> rows, boolean includeRouteLegs) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, List<PlanItemResult>> itemsByPlan = new LinkedHashMap<>();
        rows.forEach(row -> itemsByPlan.put(row.id(), new ArrayList<>()));
        var params = new MapSqlParameterSource("userId", userId).addValue("planIds", itemsByPlan.keySet());
        jdbc.query(SELECT_ITEMS, params, rs -> {
            itemsByPlan.get(rs.getLong("plan_id")).add(item(rs));
        });
        Map<Long, Map<String, SavedRouteLeg>> legsByPlan = new HashMap<>();
        if (includeRouteLegs) {
            jdbc.query(SELECT_ROUTE_LEGS, new MapSqlParameterSource("planIds", itemsByPlan.keySet()), rs -> {
                SavedRouteLeg leg = new SavedRouteLeg(rs.getLong("from_item_id"), rs.getLong("to_item_id"), rs.getInt("minutes"),
                        rs.getInt("meters"), RoutePathJson.read(json, rs.getString("path")));
                legsByPlan.computeIfAbsent(rs.getLong("plan_id"), id -> new HashMap<>())
                        .put(pairKey(leg.fromItemId(), leg.toItemId()), leg);
            });
        }
        return rows.stream()
                .map(row -> {
                    List<PlanItemResult> items = itemsByPlan.get(row.id());
                    return row.toResult(items, consecutive(items, legsByPlan.getOrDefault(row.id(), Map.of())));
                })
                .toList();
    }

    /** 지금 순서에서 이어지는 쌍의 저장 구간만, 그 순서 방향으로 */
    private static List<SavedRouteLeg> consecutive(List<PlanItemResult> items, Map<String, SavedRouteLeg> saved) {
        List<SavedRouteLeg> legs = new ArrayList<>();
        for (int i = 1; i < items.size(); i++) {
            long from = items.get(i - 1).id();
            long to = items.get(i).id();
            SavedRouteLeg leg = saved.get(pairKey(from, to));
            if (leg != null) {
                legs.add(leg.fromItemId() == from ? leg : leg.reversed());
            }
        }
        return legs;
    }

    private static String pairKey(long a, long b) {
        return Math.min(a, b) + ":" + Math.max(a, b);
    }

    @Override
    public Set<Long> findHiddenItemIds(long planId, long userId) {
        return new HashSet<>(jdbc.queryForList(SELECT_HIDDEN_ITEM_IDS,
                new MapSqlParameterSource("planId", planId).addValue("userId", userId), Long.class));
    }

    private static PlanItemResult item(ResultSet rs) throws SQLException {
        return new PlanItemResult(
                rs.getLong("id"),
                new PlanPlace(
                        rs.getObject("public_id", UUID.class),
                        rs.getString("name"),
                        rs.getString("address"),
                        rs.getString("region"),
                        rs.getDouble("lat"),
                        rs.getDouble("lng"),
                        rs.getString("category"),
                        rs.getString("source_type"),
                        rs.getString("visibility"),
                        rs.getString("description"),
                        rs.getString("image_url")),
                rs.getObject("fixed_time", LocalTime.class),
                rs.getBoolean("is_visited"));
    }

    private record PlanRow(long id, UUID publicId, String title, LocalDate date, String region, String memo,
            PlanStatus status) {

        static PlanRow of(ResultSet rs) throws SQLException {
            return new PlanRow(
                    rs.getLong("id"),
                    rs.getObject("public_id", UUID.class),
                    rs.getString("title"),
                    rs.getObject("plan_date", LocalDate.class),
                    rs.getString("region"),
                    rs.getString("memo"),
                    PlanStatus.valueOf(rs.getString("status")));
        }

        PlanResult toResult(List<PlanItemResult> items, List<SavedRouteLeg> routeLegs) {
            return new PlanResult(publicId, title, date, region, memo, status, List.copyOf(items), routeLegs);
        }
    }
}
