package com.pickong.social.application.port.in;

import com.pickong.social.application.dto.FollowUser;
import java.util.List;

/**
 * 프로필의 팔로워 · 팔로잉 목록 (#358). 프로필 조회(GET /users/{username})와 같은 기준으로 보여 줍니다.
 * <ul>
 *   <li>대상이 없거나 정상(ACTIVE) 회원이 아니면 404 USER_NOT_FOUND</li>
 *   <li>상대만 나를 차단했으면 404 (차단당한 사실을 드러내지 않음), 내가 차단했으면 빈 목록</li>
 *   <li>목록에서 빼는 사람: 정상이 아닌 회원, 나와 차단 사이인 회원</li>
 * </ul>
 * 최근 팔로우순입니다.
 */
public interface FollowListQueryUseCase {

    /** username을 팔로우하는 사람들 */
    List<FollowUser> followersOf(long viewerId, String username);

    /** username이 팔로우하는 사람들 */
    List<FollowUser> followingOf(long viewerId, String username);
}
