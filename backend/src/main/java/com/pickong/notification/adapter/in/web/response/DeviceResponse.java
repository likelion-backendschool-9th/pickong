package com.pickong.notification.adapter.in.web.response;

import com.pickong.notification.application.dto.DevicePlatform;
import com.pickong.notification.application.dto.DeviceResult;
import java.time.OffsetDateTime;

/** 내 기기 한 대 (common 5.20 DeviceDto). id는 문자열(common 5.4), FCM 토큰은 넣지 않습니다. */
public record DeviceResponse(String id, String name, DevicePlatform platform, boolean pushEnabled,
                             OffsetDateTime lastActiveAt, OffsetDateTime createdAt) {

    public static DeviceResponse from(DeviceResult r) {
        return new DeviceResponse(String.valueOf(r.id()), r.name(), r.platform(), r.pushEnabled(), r.lastActiveAt(),
                r.createdAt());
    }
}
