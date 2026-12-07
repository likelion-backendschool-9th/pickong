package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.MapCategoriesResult;

/** 회원의 내 지도 카테고리 칩 설정 (보이기 · 순서). 회원 id는 호출하는 쪽이 인증된 주체에서 꺼냅니다. */
public interface MapCategoryUseCase {

    /** 보이는 카테고리를 순서대로 돌려줍니다. 저장한 적이 없으면 기본값이고, 이때 행을 만들지 않습니다. */
    MapCategoriesResult get(long userId);
}
