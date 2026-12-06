package com.pickong.notification.adapter.out.persistence;

import com.pickong.notification.adapter.out.persistence.entity.UserDeviceJpaEntity;
import com.pickong.notification.adapter.out.persistence.repository.UserDeviceJpaRepository;
import com.pickong.notification.application.dto.DevicePlatform;
import com.pickong.notification.application.dto.DeviceResult;
import com.pickong.notification.application.port.out.DevicePersistencePort;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class DevicePersistenceAdapter implements DevicePersistencePort {

    private final UserDeviceJpaRepository repository;

    public DevicePersistenceAdapter(UserDeviceJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public List<DeviceResult> findAllOf(long userId) {
        return repository.findByUserIdOrderByLastActiveAtDescIdDesc(userId).stream()
                .map(DevicePersistenceAdapter::toResult).toList();
    }

    @Override
    public DeviceResult upsert(long userId, String token, DevicePlatform platform, String name, OffsetDateTime now) {
        repository.upsert(userId, token, platform.name(), name, now);
        return repository.findByDeviceToken(token).map(DevicePersistenceAdapter::toResult)
                .orElseThrow(() -> new IllegalStateException("방금 넣은 기기를 찾지 못함"));
    }

    @Override
    public void keepLatest(long userId, int max) {
        repository.keepLatest(userId, max);
    }

    @Override
    public Optional<DeviceResult> updatePushEnabled(long userId, long deviceId, boolean pushEnabled) {
        if (repository.updatePushEnabled(userId, deviceId, pushEnabled) == 0) {
            return Optional.empty();
        }
        return repository.findByIdAndUserId(deviceId, userId).map(DevicePersistenceAdapter::toResult);
    }

    @Override
    public boolean delete(long userId, long deviceId) {
        return repository.deleteMine(userId, deviceId) > 0;
    }

    @Override
    public void deleteByIds(Collection<Long> deviceIds) {
        repository.deleteByIds(deviceIds);
    }

    @Override
    public void deleteAllOf(long userId) {
        repository.deleteAllOf(userId);
    }

    @Override
    public int deleteInactiveBefore(OffsetDateTime cutoff) {
        return repository.deleteInactiveBefore(cutoff);
    }

    private static DeviceResult toResult(UserDeviceJpaEntity e) {
        return new DeviceResult(e.getId(), e.getName(), DevicePlatform.valueOf(e.getPlatform()), e.isPushEnabled(),
                e.getLastActiveAt(), e.getCreatedAt());
    }
}
