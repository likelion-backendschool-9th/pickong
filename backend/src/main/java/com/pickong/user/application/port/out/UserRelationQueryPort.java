package com.pickong.user.application.port.out;

/**
 * 프로필에 보여 줄 "보는 사람과의 관계" 조회 포트. follows · user_blocks(social 모듈) 테이블을 읽음
 * user 모듈은 social에 의존할 수 없어서(blueprint 6.2) in-port 대신 조회 SQL로 읽음 (6.1 조회 예외)
 * 구현: user.adapter.out.persistence.query.UserRelationQueryAdapter
 */
public interface UserRelationQueryPort {

    // viewerId가 targetId를 팔로우하는지
    boolean isFollowing(long viewerId, long targetId);

    // blockerId가 blockedId를 차단했는지 (한 방향만, #256)
    boolean hasBlocked(long blockerId, long blockedId);
}
