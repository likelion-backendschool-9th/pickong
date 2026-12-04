package com.pickong.place.application.service;

import com.pickong.common.domain.BoundingBox;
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

    /** 위도 1도의 길이(m). {@link BoundingBox#distanceMeters}와 같은 지구 반지름(6,371km)의 구로 봅니다. */
    private static final double METERS_PER_DEGREE = 6_371_000 * Math.PI / 180;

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
        return places.search(viewerId, q, center, building.address(),
                expand(building.bounds(), SAME_BUILDING_METERS), MAX_RESULTS);
    }

    /**
     * 영역을 사방으로 {@code meters}만큼 넓힙니다. 경도 1도의 길이는 위도에 따라 줄어서, 위도가 큰 쪽(극에 가까운 쪽) 기준으로
     * 넓혀 모자라지 않게 합니다. 좌표 범위(위도 ±90 · 경도 ±180)를 넘지 않게 자릅니다.
     */
    static BoundingBox expand(BoundingBox box, double meters) {
        double dLat = meters / METERS_PER_DEGREE;
        double maxAbsLat = Math.min(89.0, Math.max(Math.abs(box.south()), Math.abs(box.north())));
        double dLng = meters / (METERS_PER_DEGREE * Math.cos(Math.toRadians(maxAbsLat)));
        return new BoundingBox(
                Math.max(-180, box.west() - dLng),
                Math.max(-90, box.south() - dLat),
                Math.min(180, box.east() + dLng),
                Math.min(90, box.north() + dLat));
    }
}
