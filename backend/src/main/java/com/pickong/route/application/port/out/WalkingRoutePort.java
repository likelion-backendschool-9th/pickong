package com.pickong.route.application.port.out;

import com.pickong.common.domain.GeoPoint;

/** 외부 도보 길찾기 (지금은 카카오맵 도보 경로 조회). 한 번에 출발 하나 → 도착 하나 */
public interface WalkingRoutePort {

    /** 키가 있고 지금 부를 수 있는지 (없으면 부르지 않고 어림값을 씀) */
    boolean enabled();

    /** 걷는 길. 길이 없다는 답(NO_ROUTE)과 호출 실패(FAILED)를 나눠 돌려줍니다 */
    WalkingRouteResult walk(GeoPoint from, GeoPoint to);
}
