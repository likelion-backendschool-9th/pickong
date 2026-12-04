package com.pickong.user.application.port.in;

/**
 * 회원 집계 컬럼 증감 유스케이스.
 * 팔로우·게시물 등 다른 모듈이 같은 트랜잭션 안에서 호출합니다.
 * UPDATE로 해당 컬럼만 바꾸므로 다른 모듈이 동시에 바꾸는 값을 덮어쓰지 않습니다.
 */
public interface UserCounterUseCase {

    // 게시물 수 (users.feed_count). 게시물을 만들거나 본인이 지울 때 feed 모듈이 같은 트랜잭션에서 부름. 0 아래로는 내려가지 않음
    void incrementFeedCount(Long userId);

    void decrementFeedCount(Long userId);

    // 게시물 수를 한 번에 count만큼 줄임 (탈퇴 익명화에서 게시물을 모두 지울 때, #103). 0 아래로는 내려가지 않음
    void decrementFeedCountBy(Long userId, int count);

    void incrementFollowerCount(Long userId);

    void decrementFollowerCount(Long userId);

    void incrementFollowingCount(Long userId);

    void decrementFollowingCount(Long userId);
}
