package com.pickong.plan.domain.vo;

/**
 * 일정 상태.
 * <ul>
 *   <li>PLANNING — 계획 중. 장소 · 순서 · 고정 시간을 고침</li>
 *   <li>UPCOMING — 계획 완료. 화면은 보기 전용이고 '계획 수정'으로 PLANNING이 됨</li>
 *   <li>DONE — 방문 기록을 마침. 순서 · 고정 시간은 고정되고, 다녀온 곳은 방문 기록을 다시 해서 고침</li>
 * </ul>
 */
public enum PlanStatus {
    PLANNING,
    UPCOMING,
    DONE
}
