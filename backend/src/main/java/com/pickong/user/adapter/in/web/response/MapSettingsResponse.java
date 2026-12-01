package com.pickong.user.adapter.in.web.response;

import com.pickong.user.application.dto.MapSettings;

/**
 * 지도 설정 응답: {@code {"mapVisibility":"PUBLIC"}}
 *
 * @param mapVisibility PUBLIC(다른 회원의 지도에 내 장소를 보여 줌) | PRIVATE(보여 주지 않음)
 */
public record MapSettingsResponse(String mapVisibility) {

    public static MapSettingsResponse from(MapSettings settings) {
        return new MapSettingsResponse(settings.mapVisibility().name());
    }
}
