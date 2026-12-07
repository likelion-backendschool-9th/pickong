package com.pickong.user.application.service;

import com.pickong.user.application.dto.DefaultVisibility;
import com.pickong.user.application.dto.MapSettings;
import com.pickong.user.application.dto.NotificationSettings;
import com.pickong.user.application.port.in.UserSettingsUseCase;
import com.pickong.user.application.port.out.UserSettingsPersistencePort;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserSettingsService implements UserSettingsUseCase {

    private final UserSettingsPersistencePort settingsPersistencePort;
    private final Clock clock;

    public UserSettingsService(UserSettingsPersistencePort settingsPersistencePort, Clock clock) {
        this.settingsPersistencePort = settingsPersistencePort;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationSettings getNotificationSettings(Long userId) {
        return settingsPersistencePort.findNotificationSettings(userId).orElse(NotificationSettings.DEFAULT);
    }

    @Override
    @Transactional
    public NotificationSettings updateNotificationSettings(Long userId, NotificationSettings settings) {
        // 일정 알림 시각을 보내지 않은 요청(이전 화면)은 저장된 시각을 그대로 둡니다 (#479)
        NotificationSettings toSave = settings.planReminderTime() != null ? settings
                : settings.withPlanReminderTime(getNotificationSettings(userId).planReminderTime());
        settingsPersistencePort.saveNotificationSettings(userId, toSave, OffsetDateTime.now(clock));
        return toSave;
    }

    @Override
    @Transactional(readOnly = true)
    public MapSettings getMapSettings(Long userId) {
        return settingsPersistencePort.findMapSettings(userId).orElse(MapSettings.DEFAULT);
    }

    @Override
    @Transactional
    public MapSettings updateMapSettings(Long userId, MapSettings settings) {
        settingsPersistencePort.saveMapSettings(userId, settings, OffsetDateTime.now(clock));
        return settings;
    }

    @Override
    @Transactional(readOnly = true)
    public DefaultVisibility getDefaultVisibility(Long userId) {
        return settingsPersistencePort.findDefaultVisibility(userId).orElse(DefaultVisibility.DEFAULT);
    }

    @Override
    @Transactional
    public DefaultVisibility updateDefaultVisibility(Long userId, DefaultVisibility visibility) {
        settingsPersistencePort.saveDefaultVisibility(userId, visibility, OffsetDateTime.now(clock));
        return visibility;
    }
}
