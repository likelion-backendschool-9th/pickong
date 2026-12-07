package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.MapCategoryChips;

/**
 * 회원별 지도 카테고리 칩 설정 저장소. 구현은 place 모듈 어댑터만 가집니다.
 * <p>카테고리 목록 · 기본 칩 순서는 place_categories, 회원이 고른 값은 user_map_category_settings에 있습니다.
 */
public interface MapCategoryPersistencePort {

    /** 저장한 값이 없으면 기본값입니다. */
    MapCategoryChips findByUserId(long userId);
}
