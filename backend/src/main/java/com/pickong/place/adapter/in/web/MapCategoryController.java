package com.pickong.place.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.request.UpdateMapCategoriesRequest;
import com.pickong.place.adapter.in.web.response.MapCategoriesResponse;
import com.pickong.place.application.port.in.MapCategoryUseCase;
import com.pickong.place.domain.PlaceErrorCode;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 지도 카테고리 칩 설정 (#294). 보이는 카테고리를 칩 순서대로 주고받습니다.
 * 카테고리는 장소의 종류라 이름 변경 · 추가는 없고, 보이기/숨기기 · 순서만 회원이 정합니다.
 */
@RestController
@RequestMapping("/me/map-categories")
public class MapCategoryController {

    private final MapCategoryUseCase mapCategories;

    public MapCategoryController(MapCategoryUseCase mapCategories) {
        this.mapCategories = mapCategories;
    }

    /** GET /api/v1/me/map-categories — {@code {"categories":["CAFE","RESTAURANT",…]}}. 저장 전에는 기본값 */
    @GetMapping
    public MapCategoriesResponse get(@CurrentUser LoginUser user) {
        return MapCategoriesResponse.from(mapCategories.get(userId(user)));
    }

    /**
     * PUT /api/v1/me/map-categories — 본문 {@code {"categories":["PARK","CAFE"]}}: 보일 카테고리를 칩 순서대로.
     * 보내지 않은 카테고리는 숨기고, 빈 목록이면 모두 숨깁니다. 응답은 GET과 같습니다.
     * 본문 · 목록이 없거나, 문자열이 아닌 값 · 모르는 카테고리 · 중복이 있으면 400 INVALID_MAP_CATEGORIES (아무것도 저장하지 않음)
     */
    @PutMapping
    public MapCategoriesResponse replace(@CurrentUser LoginUser user,
            @RequestBody(required = false) UpdateMapCategoriesRequest request) {
        long userId = userId(user);
        if (request == null) {
            throw new BusinessException(PlaceErrorCode.INVALID_MAP_CATEGORIES);
        }
        return MapCategoriesResponse.from(mapCategories.replace(userId, request.toCategories()));
    }

    private static long userId(LoginUser user) {
        if (user == null || user.userId() == null || user.userId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return user.userId();
    }
}
