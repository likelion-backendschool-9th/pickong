package com.pickong.user.application.dto;

import java.util.UUID;

/**
 * 프로필 (GET /users/{username} 결과). 내 정보(MyProfile)와 달리 아이디 변경 가능 시각은 없습니다.
 * 사용자 검색(GET /search?type=user, #367)도 같은 모양으로 돌려줍니다(차단 사이는 빠지므로 blocked는 false).
 *
 * @param publicId  밖에 보여 주는 회원 id (users.public_id)
 * @param name      사용자가 정한 이름. 없으면 null
 * @param feedCount 게시물 수 (users.feed_count, 피드 기능이 갱신)
 * @param me        보는 사람 자신의 프로필인지
 * @param following 보는 사람이 이 회원을 팔로우하는지 (본인 프로필이면 false)
 * @param blocked   보는 사람이 이 회원을 차단했는지 (#179). 상대만 나를 차단했으면 프로필 자체가 404
 */
public record UserProfile(
        UUID publicId,
        String username,
        String name,
        String profileImageUrl,
        String bio,
        String region,
        long feedCount,
        long followerCount,
        long followingCount,
        boolean me,
        boolean following,
        boolean blocked) {
}
