package com.pickong.user.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.user.application.dto.MapSettings;
import com.pickong.user.application.dto.MapVisibility;
import tools.jackson.databind.JsonNode;

/**
 * PATCH /me/map-settings 요청 본문: {@code {"mapVisibility":"PRIVATE"}}
 * <p>
 * 지금은 항목이 하나라 반드시 보내야 합니다. 값은 대소문자까지 정확히 {@code PUBLIC} · {@code PRIVATE}만 받습니다.
 * Jackson의 enum 변환에 맡기지 않고 JsonNode로 받아 직접 확인하는 이유는 {@link NotificationSettingsRequest}와 같습니다
 * (잘못된 값도 공통 오류 형식 400 INVALID_INPUT으로 응답).
 */
public record MapSettingsRequest(JsonNode mapVisibility) {

    /** @throws BusinessException 400 INVALID_INPUT — 빠짐 · null · 문자열이 아님 · PUBLIC · PRIVATE가 아님 */
    public MapSettings toSettings() {
        if (mapVisibility == null || !mapVisibility.isString()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return switch (mapVisibility.asString()) {
            case "PUBLIC" -> new MapSettings(MapVisibility.PUBLIC);
            case "PRIVATE" -> new MapSettings(MapVisibility.PRIVATE);
            default -> throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        };
    }
}
