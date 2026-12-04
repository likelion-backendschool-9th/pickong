package com.pickong.notification.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.notification.application.dto.DevicePlatform;
import com.pickong.notification.application.dto.DeviceResult;
import com.pickong.notification.application.port.in.DeviceUseCase;
import com.pickong.notification.application.port.out.DevicePersistencePort;
import com.pickong.notification.domain.NotificationErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@EnableConfigurationProperties(PushDeviceProperties.class)
public class DeviceService implements DeviceUseCase {

    /** FCM 토큰은 보통 200자 안팎. 넉넉히 두되 UNIQUE 인덱스에 넣을 수 있는 길이로 막습니다 (V58 VARCHAR(1024)) */
    static final int TOKEN_MAX = 1024;
    static final int NAME_MAX = 50;

    private final DevicePersistencePort devices;
    private final PushDeviceProperties properties;
    private final Clock clock;

    public DeviceService(DevicePersistencePort devices, PushDeviceProperties properties, Clock clock) {
        this.devices = devices;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeviceResult> list(long userId) {
        return devices.findAllOf(userId);
    }

    @Override
    @Transactional
    public DeviceResult register(long userId, String token, String platform, String name) {
        String validToken = token(token);
        DevicePlatform validPlatform = platform(platform);
        DeviceResult saved = devices.upsert(userId, validToken, validPlatform, name(name, validPlatform),
                OffsetDateTime.now(clock));
        // 방금 등록한 기기는 마지막 사용이 가장 최근이라 남습니다
        devices.keepLatest(userId, MAX_DEVICES);
        return saved;
    }

    @Override
    @Transactional
    public DeviceResult updatePushEnabled(long userId, long deviceId, boolean pushEnabled) {
        return devices.updatePushEnabled(userId, deviceId, pushEnabled)
                .orElseThrow(() -> new BusinessException(NotificationErrorCode.DEVICE_NOT_FOUND));
    }

    @Override
    @Transactional
    public void remove(long userId, long deviceId) {
        if (!devices.delete(userId, deviceId)) {
            throw new BusinessException(NotificationErrorCode.DEVICE_NOT_FOUND);
        }
    }

    @Override
    @Transactional
    public void deleteAllOf(long userId) {
        devices.deleteAllOf(userId);
    }

    @Override
    @Transactional
    public int deleteStale() {
        return devices.deleteInactiveBefore(OffsetDateTime.now(clock).minus(properties.staleAfter()));
    }

    private static String token(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty() || value.length() > TOKEN_MAX) {
            throw new BusinessException(NotificationErrorCode.INVALID_DEVICE_TOKEN);
        }
        return value;
    }

    private static DevicePlatform platform(String raw) {
        if (raw != null) {
            for (DevicePlatform p : DevicePlatform.values()) {
                if (p.name().equals(raw)) {
                    return p;
                }
            }
        }
        throw new BusinessException(NotificationErrorCode.INVALID_DEVICE_PLATFORM);
    }

    /** 프론트가 만든 이름(예: Chrome · macOS)이라 길면 오류 대신 자릅니다 */
    static String name(String raw, DevicePlatform platform) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) {
            return platform.label();
        }
        if (value.codePointCount(0, value.length()) > NAME_MAX) {
            value = value.substring(0, value.offsetByCodePoints(0, NAME_MAX)).strip();
        }
        return value;
    }
}
