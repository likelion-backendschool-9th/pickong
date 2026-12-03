package com.pickong.plan.application.dto;

/**
 * 방문 기록 요청의 한 줄. 화면이 보낸 값을 그대로 담고, 서비스가 확인 · 변환합니다.
 *
 * @param id      이미 있는 항목의 id(숫자 문자열). 일정에 없었지만 들른 곳이면 null
 * @param placeId 장소 공개 id
 * @param visited 다녀왔는지 (새로 추가한 곳은 무시하고 다녀온 곳으로 넣음)
 */
public record VisitInput(String id, String placeId, boolean visited) {
}
