package com.pickong.common.domain;

/**
 * 공개 범위. 게시물 · 컬렉션 · 장소 · 설정이 같은 3단계 규칙을 씁니다.
 */
public enum Visibility {
    PUBLIC,
    FOLLOWERS,
    PRIVATE;

    /** 차단한 사이(BLOCKED)는 전체 공개여도 볼 수 없음. 그 밖에는 공개 범위별 규칙 */
    public boolean allows(ViewerRelation relation) {
        if (relation == ViewerRelation.BLOCKED) {
            return false;
        }
        return switch (this) {
            case PUBLIC -> true;
            case FOLLOWERS -> relation == ViewerRelation.OWNER || relation == ViewerRelation.FOLLOWER;
            case PRIVATE -> relation == ViewerRelation.OWNER;
        };
    }
}
