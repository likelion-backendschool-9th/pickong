package com.pickong.user.adapter.out.persistence;

import com.pickong.user.adapter.out.persistence.entity.UserSettingsJpaEntity;
import com.pickong.user.adapter.out.persistence.repository.UserSettingsJpaRepository;
import com.pickong.user.application.dto.MapSettings;
import com.pickong.user.application.dto.MapVisibility;
import com.pickong.user.application.dto.NotificationSettings;
import com.pickong.user.application.port.out.UserSettingsPersistencePort;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class UserSettingsPersistenceAdapter implements UserSettingsPersistencePort {

    private final UserSettingsJpaRepository repository;

    public UserSettingsPersistenceAdapter(UserSettingsJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<NotificationSettings> findNotificationSettings(Long userId) {
        return repository.findById(userId).map(UserSettingsPersistenceAdapter::toNotificationSettings);
    }

    @Override
    public void saveNotificationSettings(Long userId, NotificationSettings s, OffsetDateTime updatedAt) {
        repository.upsertNotificationSettings(userId, s.pushEnabled(), s.like(), s.comment(), s.follow(), s.message(),
                s.planReminder(), updatedAt);
    }

    @Override
    public Optional<MapSettings> findMapSettings(Long userId) {
        return repository.findById(userId).map(e -> new MapSettings(MapVisibility.valueOf(e.getMapVisibility())));
    }

    @Override
    public void saveMapSettings(Long userId, MapSettings settings, OffsetDateTime updatedAt) {
        repository.upsertMapSettings(userId, settings.mapVisibility().name(), updatedAt);
    }

    private static NotificationSettings toNotificationSettings(UserSettingsJpaEntity e) {
        return new NotificationSettings(e.isPushEnabled(), e.isNotificationFeedLike(), e.isNotificationComment(),
                e.isNotificationFollow(), e.isNotificationMessage(), e.isNotificationPlanReminder());
    }
}
