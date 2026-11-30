package com.pickong.social.application.port.out;

import com.pickong.social.application.dto.BlockedUser;
import java.util.List;

/**
 * 차단 목록 조회 포트. 회원 정보를 보여 주려고 users(user 모듈) 테이블을 읽음
 * 구현: social.adapter.out.persistence.query.BlockListQueryAdapter (blueprint 6.1)
 */
public interface BlockListQueryPort {

    // blocker가 차단한 회원을 최근 차단순으로. cursor가 있으면 그 차단 id보다 오래된 것만, 최대 size개
    List<BlockedUser> findBlockedUsers(Long blockerId, Long cursor, int size);
}
