package com.pickong.user.adapter.in.web.request;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.user.application.dto.NotificationSettings;
import com.pickong.user.application.dto.PlanReminderTime;
import tools.jackson.databind.JsonNode;

/**
 * PUT /me/notification-settings 요청 본문 (설정 전체):
 * {@code {"pushEnabled":true,"items":{"like":true,"comment":true,"follow":true,"message":true,"planReminder":true},
 * "planReminderTime":{"day":"DAY_BEFORE","hour":20}}}
 * <p>
 * 켜고 끄는 값을 Boolean이 아니라 JsonNode로 받는 이유는 {@link com.pickong.terms.adapter.in.web.request.UpdateAgreementRequest}와 같습니다.
 * Jackson이 숫자 0 · 1을 false · true로 바꿔 넣으므로, JSON true · false인지 직접 확인합니다. 시각도 같은 이유로 직접 확인합니다
 * (문자열 "20" · 20.5를 받지 않음).
 * {@code items.marketing}처럼 모르는 항목은 무시합니다. 마케팅 수신은 약관 API(PATCH /me/agreements)로 바꿉니다.
 * {@code planReminderTime}은 빠져도 되고(#479 이전 화면), 그러면 저장된 시각을 그대로 둡니다.
 */
public record NotificationSettingsRequest(JsonNode pushEnabled, Items items, JsonNode planReminderTime) {

    public record Items(JsonNode like, JsonNode comment, JsonNode follow, JsonNode message, JsonNode planReminder) {
    }

    /** @throws BusinessException 400 INVALID_INPUT — 항목이 빠졌거나 켜고 끄는 값이 true · false가 아니거나, 일정 알림 시각이 틀림 */
    public NotificationSettings toSettings() {
        if (items == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return new NotificationSettings(
                bool(pushEnabled),
                bool(items.like()), bool(items.comment()), bool(items.follow()), bool(items.message()), bool(items.planReminder()),
                planReminderTime(planReminderTime));
    }

    private static boolean bool(JsonNode value) {
        if (value == null || !value.isBoolean()) { // 빠짐 · null · 숫자 · 문자열 "true"
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return value.booleanValue();
    }

    /** 빠졌거나 null이면 null(그대로 둠). day는 DAY_BEFORE · SAME_DAY, hour는 6~23 정수 */
    private static PlanReminderTime planReminderTime(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        JsonNode day = value.get("day");
        JsonNode hour = value.get("hour");
        if (!value.isObject() || day == null || !day.isString() || hour == null || !hour.isIntegralNumber()
                || !hour.canConvertToInt()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        try {
            return new PlanReminderTime(PlanReminderTime.Day.valueOf(day.asString()), hour.intValue());
        } catch (IllegalArgumentException e) { // 모르는 day · 범위 밖 hour
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }
}
