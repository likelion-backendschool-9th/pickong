package com.pickong.notification.application.port.in;

import com.pickong.notification.application.dto.DeviceResult;
import java.util.List;

/** 푸시를 받는 내 기기 (common 5.21). 모두 내 기기만 다룹니다. */
public interface DeviceUseCase {

    /** 한 회원이 등록할 수 있는 기기 수. 넘으면 가장 오래 쓰지 않은 기기를 지움 */
    int MAX_DEVICES = 10;

    /** 내 기기, 마지막 사용 최근 순 */
    List<DeviceResult> list(long userId);

    /**
     * FCM 토큰을 등록합니다. 같은 토큰이 내 기기로 있으면 이름 · 마지막 사용만 바꾸고, 다른 회원의 기기로 있으면 나에게 옮기고
     * 기기별 푸시를 켭니다. 이름은 앞뒤 공백을 지우고 50자까지 자르며, 비어 있으면 플랫폼 이름입니다.
     *
     * @throws com.pickong.common.error.BusinessException 400 INVALID_DEVICE_TOKEN · INVALID_DEVICE_PLATFORM
     */
    DeviceResult register(long userId, String token, String platform, String name);

    /** 기기별 푸시 켬/끔. 내 기기가 아니면 404 DEVICE_NOT_FOUND */
    DeviceResult updatePushEnabled(long userId, long deviceId, boolean pushEnabled);

    /** 등록 해제. 내 기기가 아니면 404 DEVICE_NOT_FOUND */
    void remove(long userId, long deviceId);

    /** 탈퇴 익명화: 이 회원의 기기를 모두 지웁니다. 여러 번 불려도 결과가 같습니다 */
    void deleteAllOf(long userId);

    /**
     * 정리 작업: 마지막 사용이 {@code pickong.push.device.stale-after}보다 오래된 기기를 회원과 상관없이 지웁니다.
     * 로그인이 저절로 풀린 브라우저는 로그아웃 때의 등록 해제를 거치지 않으므로 여기서 지웁니다.
     *
     * @return 지운 기기 수
     */
    int deleteStale();
}
