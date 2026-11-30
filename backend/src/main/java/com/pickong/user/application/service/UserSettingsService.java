package com.pickong.user.application.service;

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
        settingsPersistencePort.saveNotificationSettings(userId, settings, OffsetDateTime.now(clock));
        return settings;
    }
}
