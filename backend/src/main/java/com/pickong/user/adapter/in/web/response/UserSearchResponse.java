package com.pickong.user.adapter.in.web.response;

import com.pickong.user.application.dto.UserProfile;
import java.util.List;

/**
 * GET /search?type=user 응답 (common 5.20). {@code items}는 프로필과 같은 UserDto 모양입니다.
 *
 * @param type  늘 {@code "user"}
 * @param items 찾은 회원 (최대 50명)
 */
public record UserSearchResponse(String type, List<UserProfileResponse> items) {

    public static UserSearchResponse from(List<UserProfile> users) {
        return new UserSearchResponse("user", users.stream().map(UserProfileResponse::from).toList());
    }
}
