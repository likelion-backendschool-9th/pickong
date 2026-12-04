package com.pickong.route.application.port.out;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.domain.vo.TravelLeg;
import java.util.Optional;

/** 외부 도보 길찾기 (지금은 카카오맵 도보 경로 조회). 한 번에 출발 하나 → 도착 하나 */
public interface WalkingRoutePort {

    /** 키가 있고 지금 부를 수 있는지 (없으면 부르지 않고 어림값을 씀) */
    boolean enabled();

    /** 걷는 길. 길을 못 찾았거나(너무 멂 · 근처 길 없음) 호출이 실패하면 빈 값 */
    Optional<TravelLeg> walk(GeoPoint from, GeoPoint to);
}
