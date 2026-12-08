package com.pickong.place.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.ArrayList;
import java.util.List;
import tools.jackson.databind.JsonNode;

/**
 * PUT /me/map-categories 본문: {@code {"categories":["PARK","CAFE"]}}. 보일 카테고리를 칩 순서대로 보냅니다.
 * <p>
 * List&lt;String&gt;으로 받으면 숫자 · true 같은 값도 Jackson 설정에 따라 문자열로 바뀌어 들어올 수 있어,
 * JsonNode로 받아 원소가 모두 문자열인지 직접 확인합니다(#300 MapSettingsRequest와 같은 이유).
 */
public record UpdateMapCategoriesRequest(JsonNode categories) {

    /** @throws BusinessException 400 INVALID_MAP_CATEGORIES — 빠짐 · null · 배열이 아님 · 문자열이 아닌 원소 */
    public List<String> toCategories() {
        if (categories == null || !categories.isArray()) {
            throw new BusinessException(PlaceErrorCode.INVALID_MAP_CATEGORIES);
        }
        List<String> result = new ArrayList<>(categories.size());
        for (JsonNode category : categories) {
            if (!category.isString()) {
                throw new BusinessException(PlaceErrorCode.INVALID_MAP_CATEGORIES);
            }
            result.add(category.asString());
        }
        return result;
    }
}
