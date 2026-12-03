package com.pickong.placeimport.adapter.out.persistence.query;

import com.pickong.placeimport.application.port.out.SavedPlaceLookupPort;
import java.util.Collection;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 이미 저장한 장소인지. savedplace · place 테이블을 읽기만 합니다(backend_blueprint 6.1 조회용 JOIN 예외).
 * 저장 행이 있으면 저장한 것으로 봅니다. 지워졌거나 공개가 끝난 장소는 서비스가 {@link #availableAmong}으로 먼저 거릅니다.
 */
@Component
public class SavedPlaceLookupQueryAdapter implements SavedPlaceLookupPort {

    private final NamedParameterJdbcTemplate jdbc;

    public SavedPlaceLookupQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<String> savedAmong(long userId, Collection<String> placeIds) {
        Set<UUID> ids = uuids(placeIds);
        if (ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.queryForList("""
                SELECT p.public_id::text
                  FROM saved_places s
                  JOIN places p ON p.id = s.place_id
                 WHERE s.user_id = :userId AND p.public_id IN (:ids)
                """, Map.of("userId", userId, "ids", ids), String.class));
    }

    /** 매칭(PlaceSearchQueryAdapter)과 같은 기준: 공개 · 삭제 전 */
    @Override
    public Set<String> availableAmong(Collection<String> placeIds) {
        Set<UUID> ids = uuids(placeIds);
        if (ids.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(jdbc.queryForList("""
                SELECT public_id::text FROM places
                 WHERE public_id IN (:ids) AND visibility = 'PUBLIC' AND deleted_at IS NULL
                """, Map.of("ids", ids), String.class));
    }

    private static Set<UUID> uuids(Collection<String> placeIds) {
        Set<UUID> ids = new HashSet<>();
        for (String id : placeIds) {
            try {
                ids.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // 공개 id 형식이 아니면 있는 장소일 리 없습니다.
            }
        }
        return ids;
    }
}
