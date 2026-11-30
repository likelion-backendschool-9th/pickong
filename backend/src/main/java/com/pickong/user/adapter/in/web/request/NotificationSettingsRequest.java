package com.pickong.user.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.user.application.dto.NotificationSettings;
import tools.jackson.databind.JsonNode;

/**
 * PUT /me/notification-settings 요청 본문 (설정 전체):
 * {@code {"pushEnabled":true,"items":{"like":true,"comment":true,"follow":true,"message":true,"planReminder":true}}}
 * <p>
 * 켜고 끄는 값을 Boolean이 아니라 JsonNode로 받는 이유는 {@link com.pickong.terms.adapter.in.web.request.UpdateAgreementRequest}와 같습니다.
 * Jackson이 숫자 0 · 1을 false · true로 바꿔 넣으므로, JSON true · false인지 직접 확인합니다.
 * {@code items.marketing}처럼 모르는 항목은 무시합니다. 마케팅 수신은 약관 API(PATCH /me/agreements)로 바꿉니다.
 */
public record NotificationSettingsRequest(JsonNode pushEnabled, Items items) {

    public record Items(JsonNode like, JsonNode comment, JsonNode follow, JsonNode message, JsonNode planReminder) {
    }

    /** @throws BusinessException 400 INVALID_INPUT — 항목이 빠졌거나 켜고 끄는 값이 true · false가 아님 */
    public NotificationSettings toSettings() {
        if (items == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return new NotificationSettings(
                bool(pushEnabled),
                bool(items.like()), bool(items.comment()), bool(items.follow()), bool(items.message()), bool(items.planReminder()));
    }

    private static boolean bool(JsonNode value) {
        if (value == null || !value.isBoolean()) { // 빠짐 · null · 숫자 · 문자열 "true"
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return value.booleanValue();
    }
}
