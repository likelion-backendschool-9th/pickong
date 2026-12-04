package com.pickong.route.application.dto;

import java.util.List;

/**
 * 장소 n곳 사이 이동 시간 표. {@code minutes.get(i).get(j)}는 i번째에서 j번째로 가는 시간(분)입니다.
 *
 * @param estimated 직선거리 어림값이 섞여 있으면 true (2km 초과 · 길찾기 실패 · 호출 상한 초과 구간)
 */
public record TravelMatrixResult(List<List<Integer>> minutes, boolean estimated) {

    public TravelMatrixResult {
        minutes = minutes.stream().map(List::copyOf).toList();
    }
}
