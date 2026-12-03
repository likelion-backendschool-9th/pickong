package com.pickong.plan.domain.vo;

import java.time.LocalTime;

/**
 * 일정 장소 목록을 저장할 때 들어오는 한 줄.
 *
 * @param itemId    이미 있는 항목의 id. 새로 넣은 곳이면 null
 * @param placeId   장소 내부 id
 * @param fixedTime 시간이 정해진 곳만. 없으면 null
 */
public record PlanItemDraft(Long itemId, long placeId, LocalTime fixedTime) {
}
