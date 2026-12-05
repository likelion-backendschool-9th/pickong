package com.pickong.route.application.port.out;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.domain.vo.TravelLeg;
import java.time.Duration;
import java.util.Optional;

/**
 * 길찾기 결과 캐시. 같은 두 장소를 다시 계산할 때 외부 API를 부르지 않게 합니다.
 * 카카오 운영정책상 사용자 경험 개선 목적의 캐시만 되고 최신으로 유지해야 하므로, 짧게(기본 하루) 메모리에만 둡니다.
 * 걷는 길은 오가는 방향이 같다고 보고 한 쌍을 한 번만 저장합니다(반대 방향은 경로를 뒤집어 돌려줌).
 */
public interface TravelLegCachePort {

    Optional<TravelLeg> get(GeoPoint from, GeoPoint to);

    /** ttl 동안 둡니다. 찾은 길은 길게(기본 하루), 길이 없다는 답은 짧게(기본 1시간) */
    void put(GeoPoint from, GeoPoint to, TravelLeg leg, Duration ttl);
}
