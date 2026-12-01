package com.pickong.user.application.port.in;

import com.pickong.user.application.dto.NotificationSettings;

/** 사용자 설정 유스케이스. 지금은 푸시 알림 설정만 있습니다 (지도 카테고리 · 공개 범위는 아직 없음). */
public interface UserSettingsUseCase {

    /** 내 푸시 알림 설정. 한 번도 저장하지 않았으면 기본값({@link NotificationSettings#DEFAULT})이고, 이때 행을 만들지 않습니다 */
    NotificationSettings getNotificationSettings(Long userId);

    /** 푸시 알림 설정 전체를 바꾸고 저장한 값을 돌려줍니다. 처음이면 행을 만들고, 같은 요청이 동시에 와도 행은 하나입니다 */
    NotificationSettings updateNotificationSettings(Long userId, NotificationSettings settings);
}
