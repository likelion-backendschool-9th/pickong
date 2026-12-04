package com.pickong.place.adapter.in.web;

import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.response.MapPlaceSearchResponse;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 지도 장소 검색 (common 5.20, #366 · #430). 지도 검색 · 장소 직접 추가 · DM 장소 첨부 · 일정 장소 고르기 ·
 * 링크 가져오기 위치 바로잡기가 함께 씁니다.
 * <p>고정 경로 {@code /places/search}는 장소 상세의 변수 경로 {@code /places/{placeId}}(savedplace)보다 먼저 선택됩니다.
 */
@RestController
public class MapPlaceSearchController {

    private final MapPlaceSearchUseCase mapPlaceSearchUseCase;

    public MapPlaceSearchController(MapPlaceSearchUseCase mapPlaceSearchUseCase) {
        this.mapPlaceSearchUseCase = mapPlaceSearchUseCase;
    }

    /**
     * GET /api/v1/places/search?q=&lat=&lng= — 장소 이름으로 찾기. 로그인 필수.
     * q가 없거나 비면 빈 목록입니다. lat · lng(지도 중심)를 함께 주면 같은 순위 단계 안에서 가까운 순입니다.
     * 둘 중 하나만 주거나, 숫자가 아니거나, 좌표 범위를 벗어나면 400 {@code INVALID_INPUT}입니다.
     */
    @GetMapping("/places/search")
    public List<MapPlaceSearchResponse> search(
            @CurrentUser LoginUser viewer,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String lat,
            @RequestParam(required = false) String lng) {
        return mapPlaceSearchUseCase.search(viewer.userId(), q, center(lat, lng)).stream()
                .map(MapPlaceSearchResponse::from)
                .toList();
    }

    private static GeoPoint center(String lat, String lng) {
        if (lat == null && lng == null) {
            return null;
        }
        if (lat == null || lng == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        try {
            double latitude = Double.parseDouble(lat.trim());
            double longitude = Double.parseDouble(lng.trim());
            // "NaN" · "Infinity"도 숫자로 읽히고, NaN은 GeoPoint 범위 검사를 통과하므로 따로 거릅니다.
            if (!Double.isFinite(latitude) || !Double.isFinite(longitude)) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            return new GeoPoint(latitude, longitude);
        } catch (IllegalArgumentException exception) {
            // NumberFormatException(숫자 아님)과 GeoPoint의 범위 오류
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }
}
