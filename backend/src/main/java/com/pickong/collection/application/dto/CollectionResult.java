package com.pickong.collection.application.dto;

import com.pickong.user.application.dto.UserSummary;

/**
 * 컬렉션 한 건과 소유자. 만든 직후의 응답처럼 카드 하나를 돌려줄 때 씁니다.
 *
 * @param mine 보는 사람이 소유자인지
 */
public record CollectionResult(UserSummary owner, boolean mine, CollectionSummary collection) {
}
