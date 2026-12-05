package com.pickong.route.application.port.in;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.dto.TravelLegResult;
import com.pickong.route.application.dto.TravelMatrixResult;
import java.util.List;

/**
 * 장소 사이 이동 시간. 순서를 정하지 않고 표 · 구간만 돌려줍니다(순서 최적화는 plan).
 * 걸어갈 만한 거리(2km 이하)는 실제 도보 길찾기로, 그보다 멀면 대중교통을 가정한 직선거리 어림값으로 구합니다.
 */
public interface TravelTimeQueryUseCase {

    /** 이동 시간 표를 만들 때 외부 도보 길찾기를 불러야 하는(걸어갈 만하고 캐시에 없는) 쌍의 수. 0이면 부르지 않고 끝납니다 */
    int walkingCallsNeeded(List<GeoPoint> points);

    /**
     * 좌표 n개 사이 n×n 이동 시간 표(분). 같은 순서로 돌려줍니다.
     *
     * @param allowWalkingCalls false면 외부 도보 길찾기를 부르지 않고 캐시 · 어림값만 씁니다(회원 하루 제한을 다 쓴 경우)
     */
    TravelMatrixResult matrix(List<GeoPoint> points, boolean allowWalkingCalls);

    /**
     * 이 순서대로 다닐 때 이어지는 구간들(n개면 n-1개). 지도에 그릴 경로 좌표를 함께 줍니다.
     * 외부 도보 길찾기를 부르지 않고 캐시 · 어림값만 씁니다. 동선 추천(matrix)이 먼저 캐시를 채웁니다.
     */
    List<TravelLegResult> legs(List<GeoPoint> points);
}
