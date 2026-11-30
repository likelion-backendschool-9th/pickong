package com.pickong.place.application.dto;

import java.util.Map;

/**
 * 핀 색 설정 변경. 바꿀 쪽만 채우고, 바꾸지 않을 쪽은 null입니다.
 *
 * @param userId 로그인한 회원 users.id
 * @param saved  방문 상태 이름 → 저장 핀 색 이름. 모든 방문 상태를 함께 보냅니다
 * @param system 카테고리 이름 → 시스템 핀 색 이름. 모든 카테고리를 함께 보냅니다
 */
public record UpdatePinColorsCommand(long userId, Map<String, String> saved, Map<String, String> system) {
}
