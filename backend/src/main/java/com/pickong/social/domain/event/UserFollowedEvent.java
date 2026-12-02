package com.pickong.social.domain.event;

/**
 * 팔로우를 저장했습니다. 커밋 후에 notification이 받아 팔로우된 회원에게 알립니다 (#319).
 *
 * @param followerId 팔로우한 회원 id
 * @param followeeId 팔로우된 회원 id
 */
public record UserFollowedEvent(long followerId, long followeeId) {
}
