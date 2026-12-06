package com.pickong.user.adapter.in.web.response;

import com.pickong.user.application.dto.NotificationSettings;

/** 푸시 알림 설정 응답. 프론트 NotificationSettings와 같은 모양이고, 마케팅 수신(items.marketing)은 넣지 않습니다. */
public record NotificationSettingsResponse(boolean pushEnabled, Items items) {

    public record Items(boolean like, boolean comment, boolean follow, boolean message, boolean planReminder) {
    }

    public static NotificationSettingsResponse from(NotificationSettings s) {
        return new NotificationSettingsResponse(
                s.pushEnabled(), new Items(s.like(), s.comment(), s.follow(), s.message(), s.planReminder()));
    }
}
