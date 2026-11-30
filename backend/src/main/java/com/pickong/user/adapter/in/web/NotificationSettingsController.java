package com.pickong.user.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.user.adapter.in.web.request.NotificationSettingsRequest;
import com.pickong.user.adapter.in.web.response.NotificationSettingsResponse;
import com.pickong.user.application.port.in.UserSettingsUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 푸시 알림 설정 API (설정 > 푸시 알림 설정). 로그인이 필요하고, PUT은 CSRF 헤더가 필요합니다.
 * 푸시를 실제로 보내는 기능(디바이스 등록)은 보류라 지금은 값만 저장합니다. 마케팅 수신은 약관 API(/me/agreements)가 맡습니다.
 */
@RestController
@RequestMapping("/me/notification-settings")
public class NotificationSettingsController {

    private final UserSettingsUseCase userSettingsUseCase;

    public NotificationSettingsController(UserSettingsUseCase userSettingsUseCase) {
        this.userSettingsUseCase = userSettingsUseCase;
    }

    /** GET /api/v1/me/notification-settings — 내 설정. 저장한 적이 없으면 기본값(모두 켬) */
    @GetMapping
    public NotificationSettingsResponse get(@CurrentUser LoginUser user) {
        return NotificationSettingsResponse.from(userSettingsUseCase.getNotificationSettings(user.userId()));
    }

    /** PUT /api/v1/me/notification-settings — 설정 전체를 바꾸고 저장한 값을 돌려줍니다. 항목이 빠졌거나 true · false가 아니면 400 INVALID_INPUT */
    @PutMapping
    public NotificationSettingsResponse update(@CurrentUser LoginUser user, @RequestBody NotificationSettingsRequest request) {
        return NotificationSettingsResponse.from(userSettingsUseCase.updateNotificationSettings(user.userId(), request.toSettings()));
    }
}
