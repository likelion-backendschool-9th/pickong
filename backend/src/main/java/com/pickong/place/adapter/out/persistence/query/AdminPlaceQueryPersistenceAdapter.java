package com.pickong.place.adapter.out.persistence.query;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceDetail.BusinessHours;
import com.pickong.place.application.dto.AdminPlaceDetail.HoursException;
import com.pickong.place.application.dto.AdminPlaceSummary;
import com.pickong.place.application.port.out.AdminPlaceQueryPort;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AdminPlaceQueryPersistenceAdapter implements AdminPlaceQueryPort {

    private static final String SUMMARY_COLUMNS = "p.public_id, p.name, p.address, p.category, p.source_type, p.image_url";
    private static final String ACTIVE_PUBLIC = "p.visibility = 'PUBLIC' AND p.deleted_at IS NULL";
    private static final String LIST = "SELECT " + SUMMARY_COLUMNS + " FROM places p WHERE " + ACTIVE_PUBLIC + " ORDER BY p.id";

    // 한 SELECT 스냅샷에서 상세를 읽고, 두 시간 테이블의 행을 곱하지 않습니다.
    /** 회원 상세: 공개 장소 또는 보는 회원이 만든 장소 (#312) */
    private static final String ACTIVE_VISIBLE_TO = "p.deleted_at IS NULL AND (p.visibility = 'PUBLIC' OR p.owner_id = ?)";

    private static final String DETAIL_TEMPLATE = """
            SELECT %s, p.visibility, p.description, p.owner_id, ST_Y(p.location::geometry) AS lat, ST_X(p.location::geometry) AS lng,
                   hours.day_of_week, hours.exception_date, hours.open_time, hours.close_time, hours.is_closed, hours.note
              FROM places p
              LEFT JOIN LATERAL (
                  SELECT b.day_of_week, NULL::date AS exception_date, b.open_time, b.close_time,
                         b.is_closed, NULL::text AS note
                    FROM place_business_hours b WHERE b.place_id = p.id
                  UNION ALL
                  SELECT NULL::integer, e.exception_date, e.open_time, e.close_time, e.is_closed, e.note
                    FROM place_hours_exceptions e WHERE e.place_id = p.id
              ) hours ON true
             WHERE p.public_id = ? AND %s
             ORDER BY hours.day_of_week NULLS LAST, hours.exception_date
            """;
    private static final String DETAIL = DETAIL_TEMPLATE.formatted(SUMMARY_COLUMNS, ACTIVE_PUBLIC);
    private static final String DETAIL_VISIBLE_TO = DETAIL_TEMPLATE.formatted(SUMMARY_COLUMNS, ACTIVE_VISIBLE_TO);
    private static final String DETAIL_ACTIVE = DETAIL_TEMPLATE.formatted(SUMMARY_COLUMNS, "p.deleted_at IS NULL");

    private final JdbcTemplate jdbc;

    public AdminPlaceQueryPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<AdminPlaceSummary> findActivePublicPlaces() {
        return jdbc.query(LIST, (rs, row) -> summary(rs));
    }

    @Override
    public Optional<AdminPlaceDetail> findActivePublicPlace(UUID placeId) {
        return jdbc.query(DETAIL, AdminPlaceQueryPersistenceAdapter::detail, placeId);
    }

    @Override
    public Optional<AdminPlaceDetail> findActivePlaceVisibleTo(UUID placeId, long viewerId) {
        return jdbc.query(DETAIL_VISIBLE_TO, AdminPlaceQueryPersistenceAdapter::detail, placeId, viewerId);
    }

    @Override
    public Optional<AdminPlaceDetail> findActivePlace(UUID placeId) {
        return jdbc.query(DETAIL_ACTIVE, AdminPlaceQueryPersistenceAdapter::detail, placeId);
    }

    @Override
    public boolean isImageInUse(long mediaId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM places WHERE image_media_id = ?)", Boolean.class, mediaId));
    }

    @Override
    public boolean isImageInUseByAnotherPlace(long mediaId, long placeId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM places WHERE image_media_id = ? AND id <> ?)",
                Boolean.class, mediaId, placeId));
    }

    private static AdminPlaceSummary summary(ResultSet rs) throws SQLException {
        return new AdminPlaceSummary(rs.getObject("public_id", UUID.class), rs.getString("name"),
                rs.getString("address"), rs.getString("category"), rs.getString("source_type"), rs.getString("image_url"));
    }

    private static Optional<AdminPlaceDetail> detail(ResultSet rs) throws SQLException {
        if (!rs.next()) {
            return Optional.empty();
        }
        AdminPlaceSummary place = summary(rs);
        String visibility = rs.getString("visibility");
        String description = rs.getString("description");
        Long ownerId = rs.getObject("owner_id", Long.class);
        Double lat = rs.getObject("lat", Double.class);
        Double lng = rs.getObject("lng", Double.class);
        if (lat == null || lng == null || !Double.isFinite(lat) || !Double.isFinite(lng)) {
            throw new DataIntegrityViolationException("Place has no finite coordinates: " + place.id());
        }
        List<BusinessHours> businessHours = new ArrayList<>();
        List<HoursException> exceptions = new ArrayList<>();
        do {
            Integer day = rs.getObject("day_of_week", Integer.class);
            LocalDate date = rs.getObject("exception_date", LocalDate.class);
            if (day != null) {
                businessHours.add(new BusinessHours(day, rs.getInt("open_time"), rs.getInt("close_time"),
                        rs.getBoolean("is_closed")));
            } else if (date != null) {
                exceptions.add(new HoursException(date, rs.getBoolean("is_closed"), rs.getObject("open_time", Integer.class),
                        rs.getObject("close_time", Integer.class), rs.getString("note")));
            }
        } while (rs.next());
        return Optional.of(new AdminPlaceDetail(place, visibility, lat, lng, businessHours, exceptions, description, ownerId));
    }
}
