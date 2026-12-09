package com.pickong.plan.domain.event;

/**
 * 일정 날짜를 바꿨습니다 (#495). 날짜를 바꾼 저장과 <b>같은 트랜잭션</b>에서 동기로 발행합니다.
 * <p>
 * notification이 이 일정의 일정 알림을 지워, 새 날짜에 다시 알릴 수 있게 합니다. 구독하는 쪽이 실패하면 날짜 변경도 되돌아갑니다.
 *
 * @param userId 일정 주인
 * @param planId 일정 내부 id (plans.id)
 */
public record PlanDateChangedEvent(long userId, long planId) {
}
