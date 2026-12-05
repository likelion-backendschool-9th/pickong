package com.pickong.feed.domain.event;

/**
 * 게시물 좋아요를 저장했습니다. 커밋 후에 notification이 받아 게시물 작성자에게 알립니다 (#319).
 *
 * @param feedId      게시물 내부 id
 * @param feedOwnerId 게시물 작성자 id
 * @param likerId     좋아요한 회원 id
 */
public record FeedLikedEvent(long feedId, long feedOwnerId, long likerId) {
}
