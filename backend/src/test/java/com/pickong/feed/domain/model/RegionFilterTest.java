package com.pickong.feed.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RegionFilterTest {

    @Test
    @DisplayName("빈 값은 필터 없음, 쉼표로 나눠 공백과 중복을 뺀다")
    void parses() {
        assertThat(RegionFilter.parse(null).isEmpty()).isTrue();
        assertThat(RegionFilter.parse(" ").isEmpty()).isTrue();
        assertThat(RegionFilter.parse("서울특별시 마포구, 경기도,서울특별시 마포구,").regions())
                .containsExactly("서울특별시 마포구", "경기도");
    }

    @Test
    @DisplayName("시/도 이름으로 시작하지 않거나 20개를 넘으면 400")
    void rejects() {
        assertInvalid("마포구");
        assertInvalid("서울 마포구");
        assertThat(RegionFilter.parse(districts(20)).regions()).hasSize(20);
        assertInvalid(districts(21));
    }

    private static String districts(int count) {
        return IntStream.range(0, count).mapToObj(i -> "경기도 " + i).collect(Collectors.joining(","));
    }

    private static void assertInvalid(String raw) {
        assertThatThrownBy(() -> RegionFilter.parse(raw))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(FeedErrorCode.FEED_INVALID_REGION));
    }
}
