package com.pickong.route.application.port.out;

import com.pickong.route.domain.vo.TravelLeg;

/**
 * 도보 길찾기 한 번의 결과. 길이 없다는 답(캐시해도 됨)과 호출 실패(다음에 다시 불러야 함)를 나눕니다.
 *
 * @param leg 찾았을 때만 있음
 */
public record WalkingRouteResult(Status status, TravelLeg leg) {

    public enum Status {
        /** 걷는 길을 찾음 */
        FOUND,
        /** 카카오가 길이 없다고 답함(너무 멂 · 근처 길 없음 · 결과 없음 등). 짧게 캐시해 다시 부르지 않음 */
        NO_ROUTE,
        /** 호출 실패 · 키 없음 · 쿼터 소진. 캐시하지 않음 */
        FAILED
    }

    public static WalkingRouteResult found(TravelLeg leg) {
        return new WalkingRouteResult(Status.FOUND, leg);
    }

    public static WalkingRouteResult noRoute() {
        return new WalkingRouteResult(Status.NO_ROUTE, null);
    }

    public static WalkingRouteResult failed() {
        return new WalkingRouteResult(Status.FAILED, null);
    }
}
