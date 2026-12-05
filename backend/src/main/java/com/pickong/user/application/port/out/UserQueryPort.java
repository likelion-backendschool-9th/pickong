package com.pickong.user.application.port.out;

import com.pickong.user.application.dto.ProfileBlock;

/**
 * user 모듈의 화면 조회 포트 (blueprint 4.3 · 4.4: 모듈마다 하나, 커지면 화면 단위로 나눔)
 * 지금은 프로필에 보여 줄 "보는 사람과의 관계"(팔로우 · 차단)만 있음. follows · user_blocks(social 모듈) 테이블을 읽음
 * user 모듈은 social에 의존할 수 없어서(blueprint 6.2) in-port 대신 조회 SQL로 읽음 (6.1 조회 예외)
 * 구현: user.adapter.out.persistence.query.UserQueryAdapter
 */
public interface UserQueryPort {

    // viewerId가 targetId를 팔로우하는지
    boolean isFollowing(long viewerId, long targetId);

    // viewerId와 targetId 사이의 차단 상태 (양쪽 방향을 한 번에, #179)
    ProfileBlock blockBetween(long viewerId, long targetId);
}
