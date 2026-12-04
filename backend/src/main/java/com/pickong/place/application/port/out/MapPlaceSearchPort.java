package com.pickong.place.application.port.out;

import com.pickong.common.domain.BoundingBox;
import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import java.util.List;

/**
 * 장소 검색 쿼리. 지금은 PostgreSQL({@code pg_trgm} · 자모 분해)이고,
 * 검색엔진으로 바꿀 때는 이 포트의 어댑터만 바꿉니다.
 */
public interface MapPlaceSearchPort {

    /**
     * @param viewerId 보는 회원. null이면 공개 장소만
     * @param query    앞뒤 공백을 뺀 검색어. 비어 있지 않음
     * @param center   지도 중심. null이면 거리로 정렬하지 않음
     * @param address  있으면 주소(앞뒤 공백 무시)가 이 값과 같은 장소만. null이면 주소로 거르지 않음
     * @param area     있으면 이 영역 안의 장소만. {@code address}와 함께 주거나 함께 null
     * @param limit    최대 개수 (1 이상)
     */
    List<MapPlaceSearchItem> search(Long viewerId, String query, GeoPoint center, String address, BoundingBox area,
            int limit);
}
