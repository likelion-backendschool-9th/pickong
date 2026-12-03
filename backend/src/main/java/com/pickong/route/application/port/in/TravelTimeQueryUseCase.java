package com.pickong.route.application.port.in;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.dto.TravelMatrixResult;
import java.util.List;

/** 장소 사이 이동 시간. 순서를 정하지 않고 표만 돌려줍니다(순서 최적화는 plan). */
public interface TravelTimeQueryUseCase {

    /** 좌표 n개 사이 n×n 이동 시간 표. 같은 순서로 돌려줍니다 */
    TravelMatrixResult matrix(List<GeoPoint> points);
}
