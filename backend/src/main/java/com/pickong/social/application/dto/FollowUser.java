package com.pickong.social.application.dto;

import java.util.UUID;

/**
 * 팔로워 · 팔로잉 목록의 한 사람.
 *
 * @param publicId  응답에 쓰는 회원 id (내부 id는 내보내지 않음)
 * @param name      사용자가 정한 이름. 없으면 null
 * @param following 보는 사람이 이 회원을 팔로우하는지 (목록의 팔로우 버튼)
 * @param me        보는 사람 자신인지
 */
public record FollowUser(
        UUID publicId,
        String username,
        String name,
        String profileImageUrl,
        String bio,
        String region,
        long feedCount,
        long followerCount,
        long followingCount,
        boolean following,
        boolean me) {
}
