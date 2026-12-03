package com.pickong.social.adapter.in.web.response;

import com.pickong.social.application.dto.FollowUser;

/**
 * 팔로워 · 팔로잉 목록의 한 사람. 프로필 응답(UserProfileResponse)과 같은 프론트 UserDto 모양입니다.
 *
 * @param id          users.public_id
 * @param nickname    화면에 보여 줄 이름 = 이름 ?? 아이디. 서버가 계산해서 보냅니다
 * @param isFollowing 보는 사람이 이 회원을 팔로우하는지
 * @param isBlocked   차단 사이인 회원은 목록에서 빠지므로 언제나 false
 * @param isCreator   크리에이터 기능이 생기기 전까지 false (프로필과 같음)
 */
public record FollowUserResponse(
        String id,
        String username,
        String nickname,
        String name,
        String profileImageUrl,
        String bio,
        String region,
        long postCount,
        long followerCount,
        long followingCount,
        boolean isFollowing,
        boolean isMe,
        boolean isCreator,
        boolean isBlocked) {

    public static FollowUserResponse from(FollowUser user) {
        return new FollowUserResponse(user.publicId().toString(), user.username(),
                user.name() != null ? user.name() : user.username(), user.name(), user.profileImageUrl(),
                user.bio(), user.region(), user.feedCount(), user.followerCount(), user.followingCount(),
                user.following(), user.me(), false, false);
    }
}
