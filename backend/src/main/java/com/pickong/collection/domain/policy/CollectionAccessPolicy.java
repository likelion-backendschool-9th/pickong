package com.pickong.collection.domain.policy;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;

/**
 * 컬렉션 상세를 어디까지 보여 줄지 (blueprint 5.2.2). 입력은 공개 범위 · 보는 사람과의 관계 · 관리자 숨김 · 가격 · 구매 여부입니다.
 * <ol>
 *   <li>소유자 → 전체 (비공개 · 숨김 · 유료여도)</li>
 *   <li>관리자 숨김 → 볼 수 없음 (게시물 상세와 같은 기준)</li>
 *   <li>공개 범위가 허용하지 않음 (차단 사이 포함) → 볼 수 없음</li>
 *   <li>유료이고 구매하지 않음 → 미리보기 (앞 {@value #PREVIEW_PLACE_COUNT}곳)</li>
 *   <li>그 밖 → 전체</li>
 * </ol>
 */
public final class CollectionAccessPolicy {

    /** 잠긴 유료 컬렉션에서 보여 주는 앞쪽 장소 수 */
    public static final int PREVIEW_PLACE_COUNT = 2;

    public enum AccessLevel {
        FULL,
        PREVIEW,
        NONE
    }

    private CollectionAccessPolicy() {
    }

    /**
     * @param price     null이면 무료
     * @param purchased 구매 기록이 있는지 (구매 테이블 전까지는 항상 false)
     */
    public static AccessLevel decide(Visibility visibility, ViewerRelation relation, boolean hidden,
            Integer price, boolean purchased) {
        if (relation == ViewerRelation.OWNER) {
            return AccessLevel.FULL;
        }
        if (hidden || !visibility.allows(relation)) {
            return AccessLevel.NONE;
        }
        if (price != null && !purchased) {
            return AccessLevel.PREVIEW;
        }
        return AccessLevel.FULL;
    }
}
