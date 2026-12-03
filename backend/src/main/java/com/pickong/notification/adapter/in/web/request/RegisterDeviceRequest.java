package com.pickong.notification.adapter.in.web.request;

/**
 * POST /me/devices 요청 본문: {@code {"token":"FCM 토큰","platform":"WEB","name":"Chrome · macOS"}}.
 * 확인(빈 토큰 · 모르는 플랫폼)은 DeviceUseCase.register가 합니다.
 */
public record RegisterDeviceRequest(String token, String platform, String name) {
}
