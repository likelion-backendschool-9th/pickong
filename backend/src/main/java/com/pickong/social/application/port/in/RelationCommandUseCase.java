package com.pickong.social.application.port.in;

/** 팔로우·차단 명령 유스케이스. */
public interface RelationCommandUseCase {

    /** followerId가 targetUsername을 팔로우합니다. */
    void follow(Long followerId, String targetUsername);

    /** followerId가 targetUsername을 언팔로우합니다. */
    void unfollow(Long followerId, String targetUsername);

    /**
     * blockerId가 targetUsername을 차단함. 서로의 팔로우를 모두 끊고 팔로워 · 팔로잉 수도 줄임
     *
     * @throws com.pickong.common.error.BusinessException 404 USER_NOT_FOUND, 400 CANNOT_BLOCK_SELF, 409 ALREADY_BLOCKED
     */
    void block(Long blockerId, String targetUsername);

    /**
     * 차단을 풂. 끊었던 팔로우는 되살리지 않음
     *
     * @throws com.pickong.common.error.BusinessException 404 USER_NOT_FOUND, 404 BLOCK_NOT_FOUND
     */
    void unblock(Long blockerId, String targetUsername);
}
