package com.pickong.user.application.port.out;

import com.pickong.user.application.dto.DefaultVisibility;
import com.pickong.user.application.dto.MapSettings;
import com.pickong.user.application.dto.NotificationSettings;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * 사용자 설정 저장소 (user_settings, V37 · V50 · V202612070229). 켜고 끄는 값만 있어 domain 모델 없이 dto로 주고받습니다(blueprint 4.2 2단계).
 * 알림 설정 · 지도 설정 · 기본 공개 범위는 한 행에 있지만, 저장할 때는 각자 자기 컬럼만 바꿉니다.
 */
public interface UserSettingsPersistencePort {

    /** 저장한 적이 없으면 빈 값 */
    Optional<NotificationSettings> findNotificationSettings(Long userId);

    /** 행이 없으면 만들고, 있으면 알림 설정 컬럼을 바꿉니다 (INSERT ... ON CONFLICT) */
    void saveNotificationSettings(Long userId, NotificationSettings settings, OffsetDateTime updatedAt);

    /** 저장한 적이 없으면 빈 값 */
    Optional<MapSettings> findMapSettings(Long userId);

    /** 행이 없으면 만들고, 있으면 지도 설정 컬럼만 바꿉니다 (INSERT ... ON CONFLICT) */
    void saveMapSettings(Long userId, MapSettings settings, OffsetDateTime updatedAt);

    /** 저장한 적이 없으면 빈 값 */
    Optional<DefaultVisibility> findDefaultVisibility(Long userId);

    /** 행이 없으면 만들고, 있으면 기본 공개 범위 컬럼만 바꿉니다 (INSERT ... ON CONFLICT) */
    void saveDefaultVisibility(Long userId, DefaultVisibility visibility, OffsetDateTime updatedAt);
}
