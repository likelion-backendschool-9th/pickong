package com.pickong.place.adapter.in.web.response;

import com.pickong.place.application.dto.MapCategoriesResult;
import java.util.List;

/**
 * 내 지도 카테고리 칩 설정.
 *
 * @param categories 보이는 카테고리 코드, 칩 순서대로
 */
public record MapCategoriesResponse(List<String> categories) {

    public static MapCategoriesResponse from(MapCategoriesResult result) {
        return new MapCategoriesResponse(result.categories());
    }
}
