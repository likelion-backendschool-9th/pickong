package com.pickong.place.adapter.out.persistence;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.domain.Visibility;
import com.pickong.place.application.port.out.PlacePersistencePort;
import com.pickong.place.domain.model.Place;
import com.pickong.place.domain.vo.PlaceSourceType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** 공개 장소 저장. geography 좌표는 제보 어댑터와 같이 JDBC로 넣습니다. */
@Component
public class PlacePersistenceAdapter implements PlacePersistencePort {

    private final JdbcTemplate jdbc;

    public PlacePersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Place save(Place place) {
        if (place.getId() != null) {
            throw new IllegalArgumentException("새 장소만 저장합니다.");
        }
        if (place.getLocation() == null) {
            throw new IllegalArgumentException("장소 좌표가 필요합니다.");
        }
        Long id = jdbc.queryForObject("""
                INSERT INTO places (
                    public_id, source_type, visibility, name, address, region, country_code, location,
                    category, description, phone, image_url, hours_source, hours_verified_at,
                    created_at, updated_at, deleted_at, owner_id, image_media_id
                ) VALUES (
                    ?, ?, ?, ?, ?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography,
                    ?, ?, ?, ?, ?, ?,
                    ?, ?, ?, ?, ?
                )
                RETURNING id
                """, Long.class,
                place.getPublicId(), place.getSourceType().name(), place.getVisibility().name(), place.getName(),
                place.getAddress(), place.getRegion(), place.getCountryCode(),
                place.getLocation().longitude(), place.getLocation().latitude(),
                place.getCategory(), place.getDescription(), place.getPhone(), place.getImageUrl(),
                place.getHoursSource(), place.getHoursVerifiedAt(),
                place.getCreatedAt(), place.getUpdatedAt(), place.getDeletedAt(),
                place.getOwnerId(), place.getImageMediaId());
        return place.toBuilder().id(id).build();
    }

    // 게시물 · 일정에 연결할 수 있는 장소: 회원 지도 목록 · 상세와 같은 기준 (삭제 제외, 공개이거나 본인 장소)
    // FOR SHARE: 삭제(FOR UPDATE)와 겹치면 서로 기다립니다(#538). 공유 잠금끼리는 막지 않아 연결끼리는 기다리지 않습니다.
    // 삭제를 기다린 뒤에는 PostgreSQL이 바뀐 행으로 조건을 다시 확인하므로, 삭제된 장소는 결과에서 빠집니다.
    @Override
    public Map<UUID, Long> findLinkableIds(Long userId, Collection<UUID> publicIds) {
        if (publicIds == null || publicIds.isEmpty()) {
            return Map.of();
        }
        String sql = "SELECT id, public_id FROM places WHERE public_id IN (" + JdbcIn.placeholders(publicIds.size()) + ")"
                + " AND deleted_at IS NULL AND (visibility = 'PUBLIC' OR owner_id = ?) FOR SHARE";
        Object[] args = new Object[publicIds.size() + 1];
        int i = 0;
        for (UUID publicId : publicIds) {
            args[i++] = publicId;
        }
        args[i] = userId;
        Map<UUID, Long> found = new HashMap<>();
        jdbc.query(sql, (ResultSet rs) -> {
            found.put(JdbcIn.uuid(rs, "public_id"), rs.getLong("id"));
        }, args);
        return found;
    }

    @Override
    public Map<Long, UUID> findPublicIdsByIds(Collection<Long> placeIds) {
        if (placeIds == null || placeIds.isEmpty()) {
            return Map.of();
        }
        String sql = "SELECT id, public_id FROM places WHERE id IN (" + JdbcIn.placeholders(placeIds.size()) + ")";
        Map<Long, UUID> found = new HashMap<>();
        jdbc.query(sql, (ResultSet rs) -> {
            UUID publicId = JdbcIn.uuid(rs, "public_id");
            if (publicId != null) {
                found.put(rs.getLong("id"), publicId);
            }
        }, placeIds.toArray());
        return found;
    }

    @Override
    public boolean categoryExists(String code) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM place_categories WHERE code = ?)", Boolean.class, code));
    }

    @Override
    public Optional<SubmissionSource> findSubmissionSourceForShare(long ownerId, UUID publicId) {
        return jdbc.query("""
                SELECT address, ST_Y(location::geometry) AS lat, ST_X(location::geometry) AS lng
                  FROM places
                 WHERE public_id = ? AND owner_id = ? AND deleted_at IS NULL
                   AND source_type = 'CUSTOM' AND visibility = 'PRIVATE'
                 FOR SHARE
                """, (rs, rowNum) -> new SubmissionSource(
                rs.getString("address"), rs.getObject("lat", Double.class), rs.getObject("lng", Double.class)),
                publicId, ownerId).stream().findFirst();
    }

    /**
     * 1. 원본을 복사해 넣기(이미 살아 있는 복제본이 있으면 유니크 인덱스에 걸려 넣지 않음) → 2. 넣지 않았으면 기존 복제본을 읽기.
     * ON CONFLICT는 먼저 넣은 다른 트랜잭션이 끝날 때까지 기다리므로, 2의 새 문장은 그 복제본을 봅니다.
     */
    @Override
    public Optional<Long> copyCustomPlace(long ownerId, long sourcePlaceId, OffsetDateTime now) {
        Optional<Long> inserted = jdbc.query("""
                INSERT INTO places (
                    public_id, source_type, visibility, owner_id, copied_from_place_id,
                    name, address, region, country_code, location, category, description, created_at, updated_at
                )
                SELECT gen_random_uuid(), 'CUSTOM', 'PRIVATE', ?, p.id,
                       p.name, p.address, p.region, p.country_code, p.location, p.category, p.description, ?, ?
                  FROM places p
                 WHERE p.id = ? AND p.source_type = 'CUSTOM' AND p.deleted_at IS NULL
                ON CONFLICT (owner_id, copied_from_place_id)
                   WHERE copied_from_place_id IS NOT NULL AND deleted_at IS NULL
                   DO NOTHING
                RETURNING id
                """, (rs, rowNum) -> rs.getLong("id"), ownerId, now, now, sourcePlaceId).stream().findFirst();
        if (inserted.isPresent()) {
            return inserted;
        }
        return jdbc.query("""
                SELECT c.id
                  FROM places c
                  JOIN places p ON p.id = c.copied_from_place_id
                 WHERE c.owner_id = ? AND c.copied_from_place_id = ? AND c.deleted_at IS NULL
                   AND p.source_type = 'CUSTOM' AND p.deleted_at IS NULL
                """, (rs, rowNum) -> rs.getLong("id"), ownerId, sourcePlaceId).stream().findFirst();
    }

    @Override
    public List<Place> findAll() {
        return jdbc.query(SELECT_PUBLIC + " ORDER BY id", (rs, rowNum) -> toPlace(rs));
    }

    @Override
    public List<Place> findCustomPlacesByOwner(long ownerId) {
        return jdbc.query(SELECT_COLUMNS + """
                 WHERE owner_id = ? AND source_type = 'CUSTOM' AND deleted_at IS NULL
                 ORDER BY created_at DESC, id DESC
                """, (rs, rowNum) -> toPlace(rs), ownerId);
    }

    @Override
    public Optional<Place> findOwnCustomPlaceForUpdate(long ownerId, UUID publicId) {
        return jdbc.query(SELECT_COLUMNS + """
                 WHERE public_id = ? AND owner_id = ? AND source_type = 'CUSTOM' AND deleted_at IS NULL
                 FOR UPDATE
                """, (rs, rowNum) -> toPlace(rs), publicId, ownerId).stream().findFirst();
    }

    @Override
    public void updateCustomPlace(long placeId, String name, String category, String description, OffsetDateTime now) {
        jdbc.update("UPDATE places SET name = ?, category = ?, description = ?, updated_at = ? WHERE id = ?",
                name, category, description, now, placeId);
    }

    @Override
    public void softDeleteCustomPlace(long placeId, OffsetDateTime now) {
        jdbc.update("UPDATE places SET deleted_at = ?, updated_at = ? WHERE id = ? AND deleted_at IS NULL", now, now, placeId);
    }

    private static final String SELECT_COLUMNS = """
            SELECT id, public_id, source_type, visibility, name, address, region, country_code,
                   ST_Y(location::geometry) AS lat, ST_X(location::geometry) AS lng,
                   category, description, phone, image_url, hours_source, hours_verified_at,
                   created_at, updated_at, deleted_at, owner_id, image_media_id
              FROM places
            """;

    /** 공개 조회용. 비공개 · 삭제된 장소는 읽지 않습니다. */
    private static final String SELECT_PUBLIC = SELECT_COLUMNS + """
             WHERE visibility = 'PUBLIC' AND deleted_at IS NULL
            """;

    private static Place toPlace(ResultSet rs) throws SQLException {
        return Place.builder()
                .id(rs.getLong("id"))
                .publicId(JdbcIn.uuid(rs, "public_id"))
                .sourceType(PlaceSourceType.valueOf(rs.getString("source_type")))
                .visibility(Visibility.valueOf(rs.getString("visibility")))
                .name(rs.getString("name"))
                .address(rs.getString("address"))
                .region(rs.getString("region"))
                .countryCode(rs.getString("country_code"))
                .location(new GeoPoint(rs.getDouble("lat"), rs.getDouble("lng")))
                .category(rs.getString("category"))
                .description(rs.getString("description"))
                .phone(rs.getString("phone"))
                .imageUrl(rs.getString("image_url"))
                .hoursSource(rs.getString("hours_source"))
                .hoursVerifiedAt(rs.getObject("hours_verified_at", OffsetDateTime.class))
                .createdAt(rs.getObject("created_at", OffsetDateTime.class))
                .updatedAt(rs.getObject("updated_at", OffsetDateTime.class))
                .deletedAt(rs.getObject("deleted_at", OffsetDateTime.class))
                .ownerId(rs.getObject("owner_id", Long.class))
                .imageMediaId(rs.getObject("image_media_id", Long.class))
                .build();
    }
}
