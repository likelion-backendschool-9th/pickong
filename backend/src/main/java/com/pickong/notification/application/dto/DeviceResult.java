package com.pickong.notification.application.dto;

import java.time.OffsetDateTime;

/** 내 기기 한 대. FCM 토큰은 응답에 내보내지 않아 넣지 않습니다. */
public record DeviceResult(long id, String name, DevicePlatform platform, boolean pushEnabled,
                           OffsetDateTime lastActiveAt, OffsetDateTime createdAt) {
}
