package com.pickong.notification.application.port.out;

import com.pickong.notification.application.dto.DevicePlatform;
import com.pickong.notification.application.dto.DeviceResult;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** user_devices 읽기 · 쓰기 (이 모듈 소유 테이블만) */
public interface DevicePersistencePort {

    /** 마지막 사용 최근 순 */
    List<DeviceResult> findAllOf(long userId);

    /**
     * 토큰 기준으로 넣거나 바꿉니다(한 문장, 같은 토큰이 동시에 와도 한 행). 내 기기면 기기별 푸시 · 등록 시각은 그대로,
     * 다른 회원의 기기면 나에게 옮기면서 기기별 푸시를 켜고 등록 시각을 지금으로 바꿉니다.
     */
    DeviceResult upsert(long userId, String token, DevicePlatform platform, String name, OffsetDateTime now);

    /** 마지막 사용 최근 순으로 max대만 남기고 지웁니다 */
    void keepLatest(long userId, int max);

    /** 내 기기면 바꾼 값, 아니면 빈 값 */
    Optional<DeviceResult> updatePushEnabled(long userId, long deviceId, boolean pushEnabled);

    /** 내 기기를 지웠으면 true */
    boolean delete(long userId, long deviceId);

    /** FCM이 무효라고 한 기기들 (주인과 상관없이) */
    void deleteByIds(Collection<Long> deviceIds);

    void deleteAllOf(long userId);

    /** 마지막 사용이 cutoff보다 이른 기기들 (주인과 상관없이). 지운 수 */
    int deleteInactiveBefore(OffsetDateTime cutoff);
}
