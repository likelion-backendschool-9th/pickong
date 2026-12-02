package com.pickong.user.application.dto;

import java.util.Objects;

/**
 * 내 지도 설정 (#300). 지도탭의 필터에서 고르고 계정에 저장합니다.
 *
 * @param mapScope 지도 표시 범위
 */
public record MapSettings(MapScope mapScope) {

    /** 한 번도 저장하지 않은 회원의 설정: 내 장소 + 게시물 장소. V50 컬럼 기본값과 같습니다 */
    public static final MapSettings DEFAULT = new MapSettings(MapScope.MINE_AND_FEED);

    public MapSettings {
        Objects.requireNonNull(mapScope, "mapScope");
    }
}
