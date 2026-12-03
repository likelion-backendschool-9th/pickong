package com.pickong.collection.application.dto;

import com.pickong.common.domain.Visibility;
import com.pickong.user.application.dto.UserSummary;

/**
 * 상세 조회의 재료: 삭제되지 않은 컬렉션 한 건과 소유자. 볼 수 있는지는 서비스가 CollectionAccessPolicy로 판단합니다.
 *
 * @param id      컬렉션 내부 id (구성 장소 조회용, 응답에 내보내지 않음)
 * @param hidden  관리자 숨김 여부
 * @param owner   소유자 (정상 회원만, 아니면 이 값 자체가 없음)
 * @param summary 카드 값. 표지는 보는 사람 기준으로 고른 것
 */
public record CollectionDetailSource(
        long id,
        boolean hidden,
        UserSummary owner,
        CollectionSummary summary) {

    public Visibility visibility() {
        return summary.visibility();
    }

    public Integer price() {
        return summary.price();
    }
}
