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
 * 저장 행이 있으면 저장한 것으로 봅니다. 장소가 그 뒤에 지워졌는지는 후보를 만들 때 이미 걸렀습니다.
 */
@Component
public class SavedPlaceLookupQueryAdapter implements SavedPlaceLookupPort {

    private final NamedParameterJdbcTemplate jdbc;

    public SavedPlaceLookupQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Set<String> savedAmong(long userId, Collection<String> placeIds) {
        Set<UUID> ids = new HashSet<>();
        for (String id : placeIds) {
            try {
                ids.add(UUID.fromString(id));
            } catch (IllegalArgumentException ignored) {
                // 공개 id 형식이 아니면 저장했을 리 없습니다.
            }
        }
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
}
