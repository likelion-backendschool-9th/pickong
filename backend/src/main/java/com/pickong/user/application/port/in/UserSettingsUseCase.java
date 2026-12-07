package com.pickong.user.application.port.in;

import com.pickong.user.application.dto.DefaultVisibility;
import com.pickong.user.application.dto.MapSettings;
import com.pickong.user.application.dto.NotificationSettings;

/** 사용자 설정 유스케이스. 푸시 알림 설정, 지도 표시 범위(#300), 기본 공개 범위(#482)가 있습니다 (지도 카테고리 칩은 place의 MapCategoryUseCase). */
public interface UserSettingsUseCase {

    /** 내 푸시 알림 설정. 한 번도 저장하지 않았으면 기본값({@link NotificationSettings#DEFAULT})이고, 이때 행을 만들지 않습니다 */
    NotificationSettings getNotificationSettings(Long userId);

    /**
     * 푸시 알림 설정 전체를 바꾸고 저장한 값을 돌려줍니다. 처음이면 행을 만들고, 같은 요청이 동시에 와도 행은 하나입니다.
     * 일정 알림 시각이 null이면 저장된 값(없으면 기본값)을 그대로 둡니다
     */
    NotificationSettings updateNotificationSettings(Long userId, NotificationSettings settings);

    /** 내 지도 설정. 한 번도 저장하지 않았으면 기본값({@link MapSettings#DEFAULT}, 내 장소 + 게시물 장소)이고, 이때 행을 만들지 않습니다 */
    MapSettings getMapSettings(Long userId);

    /**
     * 지도 설정을 바꾸고 저장한 값을 돌려줍니다. 처음이면 행을 만들고, 같은 요청이 동시에 와도 행은 하나입니다.
     * 같은 행의 알림 설정은 그대로 둡니다
     */
    MapSettings updateMapSettings(Long userId, MapSettings settings);

    /** 내 기본 공개 범위. 한 번도 저장하지 않았으면 기본값({@link DefaultVisibility#DEFAULT})이고, 이때 행을 만들지 않습니다 */
    DefaultVisibility getDefaultVisibility(Long userId);

    /**
     * 기본 공개 범위를 바꾸고 저장한 값을 돌려줍니다. 처음이면 행을 만들고, 같은 요청이 동시에 와도 행은 하나입니다.
     * 같은 행의 다른 설정은 그대로 둡니다
     */
    DefaultVisibility updateDefaultVisibility(Long userId, DefaultVisibility visibility);
}
