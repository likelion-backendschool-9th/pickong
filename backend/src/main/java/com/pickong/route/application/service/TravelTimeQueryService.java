package com.pickong.route.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.dto.TravelMatrixResult;
import com.pickong.route.application.port.in.TravelTimeQueryUseCase;
import com.pickong.route.domain.policy.StraightLineEstimator;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 이동 시간 표. 지금은 외부 길찾기 없이 직선거리 어림값만 씁니다(#395).
 * 길찾기를 붙일 때 여기서 외부 호출(out-port)을 먼저 하고, 실패하거나 호출 상한을 넘으면 이 어림값으로 채웁니다(backend_blueprint 5.1.5).
 * DB를 쓰지 않아 트랜잭션이 없습니다.
 */
@Service
public class TravelTimeQueryService implements TravelTimeQueryUseCase {

    @Override
    public TravelMatrixResult matrix(List<GeoPoint> points) {
        List<List<Integer>> rows = new ArrayList<>(points.size());
        for (int i = 0; i < points.size(); i++) {
            List<Integer> row = new ArrayList<>(points.size());
            for (int j = 0; j < points.size(); j++) {
                row.add(i == j ? 0 : StraightLineEstimator.minutes(points.get(i), points.get(j)));
            }
            rows.add(row);
        }
        return new TravelMatrixResult(rows, true);
    }
}
