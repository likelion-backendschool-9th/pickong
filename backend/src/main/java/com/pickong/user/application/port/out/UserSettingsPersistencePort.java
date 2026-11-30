package com.pickong.user.application.port.out;

import com.pickong.user.application.dto.NotificationSettings;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 사용자 설정 저장소 (user_settings, V37). 켜고 끄는 값만 있어 domain 모델 없이 dto로 주고받습니다(blueprint 4.2 2단계).
 */
public interface UserSettingsPersistencePort {

    /** 저장한 적이 없으면 빈 값 */
    Optional<NotificationSettings> findNotificationSettings(Long userId);

    /** 행이 없으면 만들고, 있으면 알림 설정 컬럼을 바꿉니다 (INSERT ... ON CONFLICT) */
    void saveNotificationSettings(Long userId, NotificationSettings settings, OffsetDateTime updatedAt);
}
