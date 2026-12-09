package com.pickong.monitoring.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ElapsedBucketTest {

    @ParameterizedTest(name = "{0}초 → {1}")
    @CsvSource({
            "0, UNDER_30S", "29, UNDER_30S",
            "30, UNDER_5M", "299, UNDER_5M",
            "300, UNDER_1H", "3599, UNDER_1H",
            "3600, UNDER_1D", "86399, UNDER_1D",
            "86400, OVER_1D", "9999999, OVER_1D"})
    @DisplayName("경계(30초 · 5분 · 1시간 · 1일)는 위 구간에 들어간다")
    void boundaries(long seconds, ElapsedBucket expected) {
        assertThat(ElapsedBucket.of(seconds)).isEqualTo(expected);
    }
}
