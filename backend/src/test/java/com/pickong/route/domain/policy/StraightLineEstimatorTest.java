package com.pickong.route.domain.policy;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.common.domain.GeoPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class StraightLineEstimatorTest {

    /** 기대값은 프론트 estimateTravelMinutes(shared/lib/geo.ts)로 같은 좌표를 계산한 값입니다. 화면의 "이동 약 N분"과 맞아야 합니다. */
    @ParameterizedTest(name = "{0},{1} → {2},{3} = {4}분")
    @CsvSource({
            "37.5,    127.0,    37.5,    127.0,    3",   // 같은 곳도 최소 3분
            "37.5,    127.0,    37.5,    127.001,  3",   // 걷기, 최소 3분
            "37.5,    127.0,    37.5,    127.01,   15",  // 걷기
            "37.5,    127.0,    37.5,    127.015,  23",  // 2km 바로 아래: 걷기
            "37.5,    127.0,    37.5,    127.03,   22",  // 2km 넘음: 대중교통 12분 + 거리
            "37.5446, 127.0559, 37.5826, 126.9836, 42",  // 성수 → 종로
    })
    @DisplayName("프론트 일정 화면의 이동 어림값과 같은 분")
    void matchesFrontend(double lat1, double lng1, double lat2, double lng2, int minutes) {
        assertThat(StraightLineEstimator.minutes(new GeoPoint(lat1, lng1), new GeoPoint(lat2, lng2))).isEqualTo(minutes);
    }
}
