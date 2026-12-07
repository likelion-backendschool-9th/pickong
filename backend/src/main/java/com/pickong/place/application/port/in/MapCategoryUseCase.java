package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.MapCategoriesResult;
import java.util.List;

/** 회원의 내 지도 카테고리 칩 설정 (보이기 · 순서). 회원 id는 호출하는 쪽이 인증된 주체에서 꺼냅니다. */
public interface MapCategoryUseCase {

    /** 보이는 카테고리를 순서대로 돌려줍니다. 저장한 적이 없으면 기본값이고, 이때 행을 만들지 않습니다. */
    MapCategoriesResult get(long userId);

    /**
     * 보일 카테고리를 칩 순서대로 받아 설정 전체를 바꾸고, 바뀐 설정을 돌려줍니다. 보내지 않은 카테고리는 숨김입니다.
     *
     * @param categories 보일 카테고리 코드, 칩 순서대로. 빈 목록이면 모두 숨김
     * @throws com.pickong.common.error.BusinessException INVALID_MAP_CATEGORIES: 목록이 없음, null · 모르는 코드 · 중복이 있음
     */
    MapCategoriesResult replace(long userId, List<String> categories);

    /**
     * 회원의 칩 설정을 모두 지웁니다 (탈퇴 익명화). 이미 없으면 아무것도 하지 않습니다.
     * 부른 쪽 트랜잭션에 함께 참여하므로, 실패하면 익명화도 되돌아갑니다.
     */
    void deleteAllOf(long userId);
}
