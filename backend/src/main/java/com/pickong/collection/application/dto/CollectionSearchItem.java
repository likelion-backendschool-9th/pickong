package com.pickong.collection.application.dto;

import com.pickong.user.application.dto.UserSummary;

/**
 * 컬렉션 검색 결과 한 건 (#368). 소유자가 카드마다 다르므로 카드와 소유자를 함께 담습니다.
 *
 * @param mine 보는 회원의 컬렉션인지
 */
public record CollectionSearchItem(CollectionSummary collection, UserSummary owner, boolean mine) {
}
