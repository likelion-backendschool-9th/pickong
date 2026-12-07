package com.pickong.place.adapter.in.web;

import com.pickong.common.domain.BoundingBox;
import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.response.MapPlaceSearchResponse;
import com.pickong.place.application.dto.BuildingScope;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 지도 장소 검색 (common 5.20, #366 · #430). 지도 검색 · 복합 건물 안 검색(#264) · 장소 직접 추가 · DM 장소 첨부 ·
 * 일정 장소 고르기 · 링크 가져오기 위치 바로잡기가 함께 씁니다.
 * <p>고정 경로 {@code /places/search}는 장소 상세의 변수 경로 {@code /places/{placeId}}(savedplace)보다 먼저 선택됩니다.
 */
@RestController
public class MapPlaceSearchController {

    private final MapPlaceSearchUseCase mapPlaceSearchUseCase;

    public MapPlaceSearchController(MapPlaceSearchUseCase mapPlaceSearchUseCase) {
        this.mapPlaceSearchUseCase = mapPlaceSearchUseCase;
    }

    /**
     * GET /api/v1/places/search?q=&lat=&lng=&address=&bbox= — 장소 이름으로 찾기. 로그인 필수.
     * q가 없거나 비면 빈 목록입니다. lat · lng(지도 중심)를 함께 주면 가까운 곳이 먼저입니다(1km 묶음 안에서 이름이 잘 맞는 순, #521).
     * 둘 중 하나만 주거나, 숫자가 아니거나, 좌표 범위를 벗어나면 400 {@code INVALID_INPUT}입니다.
     * <p>{@code address} · {@code bbox}(서,남,동,북)를 함께 주면 그 복합 건물 안에서만 찾습니다(#264).
     * 하나만 주거나, bbox 형식이 틀리거나 한 변이 16km를 넘거나, 지도 중심(lat · lng)과 함께 주면 400 {@code INVALID_INPUT}입니다.
     * 공백뿐인 address는 주지 않은 것으로 봅니다.
     */
    @GetMapping("/places/search")
    public List<MapPlaceSearchResponse> search(
            @CurrentUser LoginUser viewer,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String lat,
            @RequestParam(required = false) String lng,
            @RequestParam(required = false) String address,
            @RequestParam(required = false) String bbox) {
        GeoPoint center = center(lat, lng);
        BuildingScope building = building(address, bbox);
        if (center != null && building != null) {
            // 건물 안은 좁아 거리 정렬이 의미 없고, 두 조건을 함께 받는 화면도 없습니다.
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return mapPlaceSearchUseCase.search(viewer.userId(), q, center, building).stream()
                .map(MapPlaceSearchResponse::from)
                .toList();
    }

    private static BuildingScope building(String address, String bbox) {
        boolean hasAddress = address != null && !address.isBlank();
        if (!hasAddress && bbox == null) {
            return null;
        }
        if (!hasAddress || bbox == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        try {
            BoundingBox bounds = BoundingBox.parse(bbox);
            if (bounds.isTooLarge()) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            return new BuildingScope(address, bounds);
        } catch (IllegalArgumentException exception) {
            // NumberFormatException(숫자 아님), 네 값이 아님, 좌표 범위 · 순서 오류
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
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
