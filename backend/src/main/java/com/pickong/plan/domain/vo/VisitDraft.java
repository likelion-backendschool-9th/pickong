package com.pickong.plan.domain.vo;

/**
 * 방문 기록의 한 줄. 기록한 뒤의 일정 장소 목록을 순서대로 받습니다.
 *
 * @param itemId  이미 있는 항목의 id. 일정에 없었지만 들른 곳(새로 추가)이면 null
 * @param placeId 장소 내부 id
 * @param visited 다녀왔는지. 새로 추가한 곳은 언제나 다녀온 곳입니다
 */
public record VisitDraft(Long itemId, long placeId, boolean visited) {
}
