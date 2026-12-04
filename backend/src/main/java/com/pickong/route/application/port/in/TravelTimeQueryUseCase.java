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

    /** 좌표 n개 사이 n×n 이동 시간 표(분). 같은 순서로 돌려줍니다 */
    TravelMatrixResult matrix(List<GeoPoint> points);

    /** 이 순서대로 다닐 때 이어지는 구간들(n개면 n-1개). 지도에 그릴 경로 좌표를 함께 줍니다 */
    List<TravelLegResult> legs(List<GeoPoint> points);
}
