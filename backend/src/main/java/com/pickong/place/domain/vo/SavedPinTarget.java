package com.pickong.place.domain.vo;

/**
 * 저장 핀 색을 고르는 대상. 저장 장소의 방문 상태(savedplace의 visit_status)와 같은 이름입니다.
 * <p>savedplace 도메인을 쓰지 않도록 핀 색 설정의 키로 따로 둡니다 (backend_blueprint.md 6.1).
 */
public enum SavedPinTarget {
    WANT_TO_GO,
    VISITED
}
