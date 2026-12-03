package com.pickong.social.application.port.out;

import com.pickong.social.application.dto.FollowUser;
import java.util.List;

/**
 * 팔로워 · 팔로잉 목록 SQL. 정상(ACTIVE) 회원만, 보는 사람과 차단 사이인 회원은 빼고, 최근 팔로우순으로 읽습니다.
 */
public interface FollowListQueryPort {

    List<FollowUser> findFollowers(long targetId, long viewerId);

    List<FollowUser> findFollowing(long targetId, long viewerId);
}
