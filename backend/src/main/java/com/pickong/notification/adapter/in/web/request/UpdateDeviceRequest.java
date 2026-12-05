package com.pickong.notification.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import tools.jackson.databind.JsonNode;

/**
 * PATCH /me/devices/{deviceId} 요청 본문: {@code {"pushEnabled":false}}.
 * Jackson이 숫자 0 · 1을 false · true로 바꿔 넣으므로 JsonNode로 받아 JSON true · false인지 직접 확인합니다
 * (NotificationSettingsRequest와 같음).
 */
public record UpdateDeviceRequest(JsonNode pushEnabled) {

    /** @throws BusinessException 400 INVALID_INPUT — 빠졌거나 true · false가 아님 */
    public boolean toPushEnabled() {
        if (pushEnabled == null || !pushEnabled.isBoolean()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return pushEnabled.booleanValue();
    }
}
