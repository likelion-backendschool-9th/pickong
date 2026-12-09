package com.pickong.user.application.port.in;

import com.pickong.user.application.dto.InterestCatalogGroup;
import java.util.Collection;
import java.util.List;

/** 회원 관심사(#595). 가입 때 auth 모듈이 저장하고, 가입 뒤에는 회원이 직접 바꿈 */
public interface UserInterestUseCase {

    /** 고를 수 있는 관심사 전체 목록. 묶음 순서 · 개수 규칙 포함 */
    List<InterestCatalogGroup> catalog();

    /** 내가 고른 관심사 코드 (목록 순서). 고른 적 없는 기존 회원은 빈 목록 */
    List<String> getInterests(Long userId);

    /** 내가 고른 장소 취향(PLACE 묶음)과 짝이 되는 장소 카테고리 (중복 없음, 목록 순서). 추천이 게시물 장소 카테고리와 비교함. 고른 적 없으면 빈 목록 */
    List<String> getPlaceCategories(Long userId);

    /**
     * 관심사를 보낸 목록으로 통째로 바꾸고 저장한 코드를 돌려줌 (목록 순서)
     * 규칙에 맞지 않으면 400(INVALID_INTEREST · INTEREST_COUNT_OUT_OF_RANGE)이고 아무것도 바꾸지 않음
     */
    List<String> replaceInterests(Long userId, Collection<String> codes);
}
