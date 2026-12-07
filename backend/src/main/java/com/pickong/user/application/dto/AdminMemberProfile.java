package com.pickong.user.application.dto;

import java.time.OffsetDateTime;

/** 관리자 회원 상세에 필요한 계정 정보. 이메일·비밀번호는 넣지 않습니다. */
public record AdminMemberProfile(
        long id,
        String username,
        String nickname,
        String profileImageUrl,
        String status,
        OffsetDateTime joinedAt,
        long followerCount,
        long followingCount) {
}
