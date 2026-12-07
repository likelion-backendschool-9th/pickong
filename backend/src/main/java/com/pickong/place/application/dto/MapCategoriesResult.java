package com.pickong.place.application.dto;

import com.pickong.place.domain.model.MapCategoryChips;
import java.util.List;

/**
 * 내 지도 카테고리 칩 설정.
 *
 * @param categories 보이는 카테고리 코드, 칩 순서대로 (숨긴 카테고리는 없음)
 */
public record MapCategoriesResult(List<String> categories) {

    public static MapCategoriesResult from(MapCategoryChips chips) {
        return new MapCategoriesResult(chips.visible());
    }
}
