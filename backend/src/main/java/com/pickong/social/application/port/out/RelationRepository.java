package com.pickong.social.application.port.out;

import java.util.List;

/** 팔로우 · 차단 저장소 포트. */
public interface RelationRepository {

    void saveFollow(Long followerId, Long followeeId);

    /** 팔로우 관계를 삭제합니다. 존재하지 않으면 false를 반환합니다. */
    boolean deleteFollow(Long followerId, Long followeeId);

    boolean existsFollow(Long followerId, Long followeeId);

    List<Long> findFollowingIds(Long followerId);

    /** followeeId를 팔로우하는 회원 id */
    List<Long> findFollowerIds(Long followeeId);

    /**
     * 두 회원 사이의 관계(팔로우 · 차단)를 바꾸기 전에 잡는 잠금. 호출한 트랜잭션이 끝날 때 풀림
     * 팔로우와 차단이 동시에 오면 "차단 없음 확인 → 팔로우 저장" 사이에 차단이 끼어들어 둘 다 남을 수 있어,
     * 같은 두 사람에 대한 관계 변경은 한 번에 하나씩만 하게 함. a · b 순서와 상관없이 같은 잠금
     */
    void lockPair(Long userA, Long userB);

    /** 차단을 저장함. 이미 차단했으면 저장하지 않고 false (동시 요청도 UNIQUE로 1행만) */
    boolean saveBlock(Long blockerId, Long blockedId);

    /** 차단을 지움. 차단 관계가 없으면 false */
    boolean deleteBlock(Long blockerId, Long blockedId);

    /** blocker가 blocked를 차단했는지 (한 방향) */
    boolean existsBlock(Long blockerId, Long blockedId);

    /** 둘 중 누구든 상대를 차단했는지 (양방향) */
    boolean existsBlockEitherWay(Long userA, Long userB);

    /** userId와 차단 사이인 회원 id (내가 차단했거나 나를 차단한 사람) */
    List<Long> findBlockedUserIdsEitherWay(Long userId);
}
