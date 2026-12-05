package com.pickong.place.adapter.out.persistence;

import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.port.out.AdminPlaceMutationPort;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AdminPlaceMutationPersistenceAdapter implements AdminPlaceMutationPort {

    private final JdbcTemplate jdbc;

    public AdminPlaceMutationPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<LockedPlace> lockActivePublic(UUID placeId) {
        return jdbc.query("""
                SELECT id, source_type, name, address, category, image_media_id, image_url,
                       ST_Y(location::geometry) AS lat, ST_X(location::geometry) AS lng
                  FROM places
                 WHERE public_id = ? AND visibility = 'PUBLIC' AND deleted_at IS NULL
                   FOR UPDATE
                """, rs -> {
            if (!rs.next()) {
                return Optional.empty();
            }
            Double lat = rs.getObject("lat", Double.class);
            Double lng = rs.getObject("lng", Double.class);
            if (lat == null || lng == null || !Double.isFinite(lat) || !Double.isFinite(lng)) {
                throw new DataIntegrityViolationException("Place has no finite coordinates: " + placeId);
            }
            return Optional.of(new LockedPlace(rs.getLong("id"), rs.getString("source_type"),
                    new EditableFields(rs.getString("name"), rs.getString("address"), rs.getString("category"),
                            new GeoPoint(lat, lng),
                            rs.getObject("image_media_id", Long.class), rs.getString("image_url"))));
        }, placeId);
    }

    @Override
    public void update(long placeId, EditableFields fields, boolean locationChanged, OffsetDateTime now) {
        requireOneRow(jdbc.update("""
                UPDATE places
                   SET name = ?, address = ?, category = ?, image_media_id = ?, image_url = ?, updated_at = ?,
                       location = CASE WHEN ? THEN ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography ELSE location END
                 WHERE id = ? AND visibility = 'PUBLIC' AND source_type = 'SYSTEM' AND deleted_at IS NULL
                """, fields.name(), fields.address(), fields.category(), fields.imageMediaId(), fields.imageUrl(), now,
                locationChanged, fields.location().longitude(), fields.location().latitude(), placeId));
    }

    @Override
    public void softDelete(long placeId, OffsetDateTime now) {
        requireOneRow(jdbc.update("""
                UPDATE places SET deleted_at = ?, updated_at = ?
                 WHERE id = ? AND visibility = 'PUBLIC' AND source_type = 'SYSTEM' AND deleted_at IS NULL
                """, now, now, placeId));
    }

    private static void requireOneRow(int updated) {
        if (updated != 1) {
            throw new IllegalStateException("Locked place was not updated");
        }
    }
}
