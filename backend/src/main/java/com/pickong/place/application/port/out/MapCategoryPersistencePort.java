package com.pickong.place.application.port.out;

import com.pickong.place.domain.model.MapCategoryChips;
import com.pickong.place.domain.model.MapCategoryChips.CategoryDefault;
import java.util.List;

/**
 * 회원별 지도 카테고리 칩 설정 저장소. 구현은 place 모듈 어댑터만 가집니다.
 * <p>카테고리 목록 · 기본 칩 순서는 place_categories, 회원이 고른 값은 user_map_category_settings에 있습니다.
 */
public interface MapCategoryPersistencePort {

    /** 모든 카테고리와 기본 칩 순서 */
    List<CategoryDefault> findCategories();

    /** 저장한 값이 없으면 기본값입니다. */
    MapCategoryChips findByUserId(long userId);

    /** 모든 카테고리의 보이기 여부 · 순서를 덮어씁니다. 같은 회원의 요청이 동시에 와도 기본 키 충돌이 나지 않습니다. */
    void save(long userId, MapCategoryChips chips);

    /** 이 회원의 칩 설정 행을 모두 지웁니다. 없으면 아무것도 하지 않습니다. */
    void deleteByUserId(long userId);
}
