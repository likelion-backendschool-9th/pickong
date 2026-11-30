package com.pickong.place.application.dto;

import com.pickong.place.domain.model.PinColors;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 핀 색 설정 전체. 모든 방문 상태 · 카테고리에 색이 있습니다 (저장하지 않은 항목은 기본 색).
 *
 * @param saved  방문 상태 이름 → 저장 핀 색 이름 (방문 상태 순서)
 * @param system 카테고리 코드 → 시스템 핀 색 이름 (place_categories 순서)
 */
public record PinColorsResult(Map<String, String> saved, Map<String, String> system) {

    public static PinColorsResult from(PinColors colors) {
        Map<String, String> saved = new LinkedHashMap<>();
        colors.saved().forEach((target, color) -> saved.put(target.name(), color.name()));
        Map<String, String> system = new LinkedHashMap<>();
        colors.system().forEach((category, color) -> system.put(category, color.name()));
        return new PinColorsResult(Collections.unmodifiableMap(saved), Collections.unmodifiableMap(system));
    }
}
