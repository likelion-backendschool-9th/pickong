package com.pickong.user.adapter.in.web.response;

import com.pickong.user.application.dto.MapSettings;

/**
 * 내 지도 설정 응답 (#300): {@code {"mapScope":"MINE_AND_FEED"}}
 *
 * @param mapScope MINE_AND_FEED(내 장소 + 게시물 장소) | ALL(+ SYSTEM 장소) | MINE_ONLY(내 장소만)
 */
public record MapSettingsResponse(String mapScope) {

    public static MapSettingsResponse from(MapSettings settings) {
        return new MapSettingsResponse(settings.mapScope().name());
    }
}
