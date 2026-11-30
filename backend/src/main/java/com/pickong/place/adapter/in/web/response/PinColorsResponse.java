package com.pickong.place.adapter.in.web.response;

import com.pickong.place.application.dto.PinColorsResult;
import java.util.Map;

/**
 * 핀 색 설정 전체. 모든 방문 상태 · 카테고리에 색이 있습니다.
 *
 * @param saved  방문 상태 → 저장 핀 팔레트 키
 * @param system 카테고리 → 시스템 핀 팔레트 키
 */
public record PinColorsResponse(Map<String, String> saved, Map<String, String> system) {

    public static PinColorsResponse from(PinColorsResult result) {
        return new PinColorsResponse(result.saved(), result.system());
    }
}
