package com.pickong.user.domain.vo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.user.domain.UserErrorCode;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InterestSelectionTest {

    private static void assertError(List<String> codes, UserErrorCode code) {
        assertThatThrownBy(() -> InterestSelection.of(codes))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(code);
    }

    @Test
    @DisplayName("장소 취향 1개만 골라도 되고, 묶음마다 3개까지 고를 수 있다")
    void validCounts() {
        assertThat(InterestSelection.of(List.of("CAFE_TOUR")).interests()).containsExactly(Interest.CAFE_TOUR);
        assertThat(InterestSelection.of(List.of("CAFE_TOUR", "SHOP", "DRINKS", "QUIET_COZY", "RETRO", "TRENDY",
                "SOLO", "WITH_PET", "WITH_FAMILY", "HALF_DAY", "FULL_DAY", "WALKING_COURSE")).interests()).hasSize(12);
    }

    @Test
    @DisplayName("장소 취향이 0개(null · 빈 목록 · 다른 묶음만)거나 4개면 INTEREST_COUNT_OUT_OF_RANGE")
    void placeCountOutOfRange() {
        assertError(null, UserErrorCode.INTEREST_COUNT_OUT_OF_RANGE);
        assertError(List.of(), UserErrorCode.INTEREST_COUNT_OUT_OF_RANGE);
        assertError(List.of("SOLO", "QUIET_COZY"), UserErrorCode.INTEREST_COUNT_OUT_OF_RANGE);
        assertError(List.of("CAFE_TOUR", "SHOP", "DRINKS", "ATTRACTION"), UserErrorCode.INTEREST_COUNT_OUT_OF_RANGE);
    }

    @Test
    @DisplayName("선택 묶음도 4개면 INTEREST_COUNT_OUT_OF_RANGE")
    void optionalGroupOverMax() {
        assertError(List.of("CAFE_TOUR", "WALKING_COURSE", "HALF_DAY", "FULL_DAY", "RAINY_DAY_INDOOR"),
                UserErrorCode.INTEREST_COUNT_OUT_OF_RANGE);
    }

    @Test
    @DisplayName("모르는 코드 · 소문자 · null 원소 · 중복은 INVALID_INTEREST")
    void invalidCodes() {
        assertError(List.of("CAFE_TOUR", "UNKNOWN"), UserErrorCode.INVALID_INTEREST);
        assertError(List.of("cafe_tour"), UserErrorCode.INVALID_INTEREST);
        assertError(Arrays.asList("CAFE_TOUR", null), UserErrorCode.INVALID_INTEREST);
        assertError(List.of("CAFE_TOUR", "CAFE_TOUR"), UserErrorCode.INVALID_INTEREST);
    }

    @Test
    @DisplayName("장소 취향은 모두 장소 카테고리 짝이 있고, 나머지 묶음은 짝이 없다")
    void categoryPairs() {
        for (Interest interest : Interest.values()) {
            if (interest.group() == InterestGroup.PLACE) {
                assertThat(interest.category()).as(interest.name()).isNotNull();
            } else {
                assertThat(interest.category()).as(interest.name()).isNull();
            }
        }
        assertThat(Interest.values()).hasSize(27);
    }
}
