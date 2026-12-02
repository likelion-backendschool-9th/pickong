package com.pickong.user.application.dto;

/**
 * 지도 표시 범위 (#300): 내 지도(지도탭)에 어떤 핀을 그릴지. 내 장소는 내가 찜콩(저장)한 장소 전체입니다
 * (직접 만든 장소 · SYSTEM 장소를 가져온 것 모두). 게시물 장소는 내가 볼 수 있는 게시물에 올라간 장소입니다.
 */
public enum MapScope {
    /** 내 장소 + 게시물 장소 (기본) */
    MINE_AND_FEED,
    /** 내 장소 + 게시물 장소 + SYSTEM 장소 */
    ALL,
    /** 내 장소만 */
    MINE_ONLY
}
