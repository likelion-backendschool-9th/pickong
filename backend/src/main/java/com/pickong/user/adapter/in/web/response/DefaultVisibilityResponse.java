package com.pickong.user.adapter.in.web.response;

import com.pickong.user.application.dto.DefaultVisibility;

/**
 * 기본 공개 범위 응답 (#482): {@code {"post":"PUBLIC","collection":"PRIVATE"}}
 *
 * @param post       새 게시물의 공개 범위 PUBLIC | FOLLOWERS | PRIVATE
 * @param collection 새 컬렉션의 공개 범위 PUBLIC | FOLLOWERS | PRIVATE
 */
public record DefaultVisibilityResponse(String post, String collection) {

    public static DefaultVisibilityResponse from(DefaultVisibility v) {
        return new DefaultVisibilityResponse(v.post().name(), v.collection().name());
    }
}
