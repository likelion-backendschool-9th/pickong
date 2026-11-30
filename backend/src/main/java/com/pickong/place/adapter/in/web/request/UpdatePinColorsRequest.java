package com.pickong.place.adapter.in.web.request;

import java.util.Map;

/**
 * PUT /me/pin-colors 본문. 바꿀 쪽만 보냅니다.
 *
 * @param saved  방문 상태 → 저장 핀 팔레트 키. 보낼 때는 모든 방문 상태를 채웁니다
 * @param system 카테고리 → 시스템 핀 팔레트 키. 보낼 때는 모든 카테고리를 채웁니다
 */
public record UpdatePinColorsRequest(Map<String, String> saved, Map<String, String> system) {
}
