package com.pickong.user.application.dto;

import java.util.Objects;

/**
 * 지도 설정 (설정 > 지도 공개 범위).
 * ERD의 {@code map_scope}(내 지도에 어떤 장소를 볼지)는 아직 다루지 않습니다.
 *
 * @param mapVisibility 내 저장 장소 · 게시물 첨부 장소를 다른 회원의 지도에 보여 줄지
 */
public record MapSettings(MapVisibility mapVisibility) {

    /** 한 번도 저장하지 않은 회원의 설정: 공개. V41 컬럼 기본값과 같습니다 */
    public static final MapSettings DEFAULT = new MapSettings(MapVisibility.PUBLIC);

    public MapSettings {
        Objects.requireNonNull(mapVisibility, "mapVisibility");
    }
}
