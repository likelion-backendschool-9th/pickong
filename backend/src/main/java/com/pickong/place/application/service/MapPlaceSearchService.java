package com.pickong.place.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.BuildingScope;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import com.pickong.place.application.port.out.MapPlaceSearchPort;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MapPlaceSearchService implements MapPlaceSearchUseCase {

    private final MapPlaceSearchPort places;

    public MapPlaceSearchService(MapPlaceSearchPort places) {
        this.places = places;
    }

    @Override
    public List<MapPlaceSearchItem> search(Long viewerId, String query, GeoPoint center, BuildingScope building) {
        String q = query == null ? "" : query.strip();
        if (q.isEmpty()) {
            return List.of();
        }
        if (building == null) {
            return places.search(viewerId, q, center, null, null, MAX_RESULTS);
        }
        return places.search(viewerId, q, center, building.address(), building.bounds(), MAX_RESULTS);
    }
}
