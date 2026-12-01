package com.pickong.user.application.dto;

/**
 * 지도 공개 범위: 내 저장 장소 · 게시물 첨부 장소를 다른 회원의 지도에 보여 줄지.
 * 보여 주거나 말거나 둘 중 하나라 공통 {@link com.pickong.common.domain.Visibility}(FOLLOWERS 포함) 대신 따로 둡니다.
 */
public enum MapVisibility {
    /** 다른 회원의 지도에 보여 줌 (기본) */
    PUBLIC,
    /** 보여 주지 않음 */
    PRIVATE
}
