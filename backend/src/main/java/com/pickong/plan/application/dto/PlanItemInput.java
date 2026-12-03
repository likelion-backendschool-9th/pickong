package com.pickong.plan.application.dto;

/**
 * 장소 목록 저장 요청의 한 줄. 화면이 보낸 값을 그대로 담고, 서비스가 확인 · 변환합니다.
 *
 * @param id        이미 있는 항목의 id(숫자 문자열). 새로 넣은 곳(화면의 tmp-…)이면 숫자가 아니어도 됩니다
 * @param placeId   장소 공개 id
 * @param fixedTime HH:mm 또는 null
 */
public record PlanItemInput(String id, String placeId, String fixedTime) {
}
