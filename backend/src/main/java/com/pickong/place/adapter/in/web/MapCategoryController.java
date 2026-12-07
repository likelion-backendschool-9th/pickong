package com.pickong.place.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.place.adapter.in.web.response.MapCategoriesResponse;
import com.pickong.place.application.port.in.MapCategoryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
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

    private static long userId(LoginUser user) {
        if (user == null || user.userId() == null || user.userId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return user.userId();
    }
}
