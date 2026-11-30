package com.pickong.common.domain;

/**
 * 조회하는 사람과 콘텐츠 소유자의 관계. {@link Visibility#allows(ViewerRelation)}의 입력이며, 값은 social 모듈이 계산합니다.
 */
public enum ViewerRelation {
    OWNER,
    FOLLOWER,
    OTHER,
    ANONYMOUS,
    /** 둘 중 누구든 상대를 차단한 사이 (#179). 공개 범위와 상관없이 아무것도 볼 수 없음 */
    BLOCKED
}
