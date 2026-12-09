package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RecommendationMixerTest {

    private static List<Long> ids(long from, int count) {
        return java.util.stream.LongStream.range(from, from + count).boxed().toList();
    }

    @Test
    @DisplayName("두 줄기가 충분하면 취향 탐색 취향 탐색 취향 순서로 3 : 2로 채운다")
    void interleavesThreeToTwo() {
        // 취향은 1xx, 탐색은 2xx
        RecommendationMixer.Mixed mixed = RecommendationMixer.mix(ids(100, 20), ids(200, 20), 10);

        assertThat(mixed.ids()).containsExactly(100L, 200L, 101L, 201L, 102L, 103L, 202L, 104L, 203L, 105L);
        assertThat(mixed.tasteUsed()).isEqualTo(6);
        assertThat(mixed.exploreUsed()).isEqualTo(4);
        assertThat(mixed.hasNext()).isTrue();
    }

    @Test
    @DisplayName("한 페이지 20개면 취향 12개, 탐색 8개")
    void twentyIsTwelveToEight() {
        RecommendationMixer.Mixed mixed = RecommendationMixer.mix(ids(100, 21), ids(200, 21), 20);

        assertThat(mixed.ids()).hasSize(20);
        assertThat(mixed.tasteUsed()).isEqualTo(12);
        assertThat(mixed.exploreUsed()).isEqualTo(8);
    }

    @Test
    @DisplayName("취향 글이 모자라면 탐색으로 채우고, 취향이 없으면 탐색만 최신순 그대로")
    void fillsFromOtherStream() {
        RecommendationMixer.Mixed few = RecommendationMixer.mix(ids(100, 1), ids(200, 10), 5);
        assertThat(few.ids()).containsExactly(100L, 200L, 201L, 202L, 203L);
        assertThat(few.tasteUsed()).isEqualTo(1);
        assertThat(few.exploreUsed()).isEqualTo(4);

        RecommendationMixer.Mixed none = RecommendationMixer.mix(List.of(), ids(200, 6), 5);
        assertThat(none.ids()).containsExactly(200L, 201L, 202L, 203L, 204L);
        assertThat(none.hasNext()).isTrue();
    }

    @Test
    @DisplayName("탐색 글이 모자라면 취향으로 채운다")
    void fillsFromTaste() {
        RecommendationMixer.Mixed mixed = RecommendationMixer.mix(ids(100, 10), ids(200, 1), 5);

        assertThat(mixed.ids()).containsExactly(100L, 200L, 101L, 102L, 103L);
    }

    @Test
    @DisplayName("후보를 다 쓰면 hasNext가 false이고, 둘 다 비면 빈 페이지")
    void exhausted() {
        RecommendationMixer.Mixed done = RecommendationMixer.mix(ids(100, 2), ids(200, 1), 10);
        assertThat(done.ids()).containsExactly(100L, 200L, 101L);
        assertThat(done.hasNext()).isFalse();

        RecommendationMixer.Mixed empty = RecommendationMixer.mix(List.of(), List.of(), 10);
        assertThat(empty.ids()).isEmpty();
        assertThat(empty.hasNext()).isFalse();
    }

    @Test
    @DisplayName("limit+1개씩 받았을 때 정확히 limit개로 끝나면 남은 후보가 있어 hasNext가 true")
    void hasNextWhenLeftover() {
        // limit 2, 각 줄기 3개(= limit+1): 취향 1개 + 탐색 1개를 쓰고 2개가 남음
        RecommendationMixer.Mixed mixed = RecommendationMixer.mix(ids(100, 3), ids(200, 3), 2);

        assertThat(mixed.ids()).containsExactly(100L, 200L);
        assertThat(mixed.hasNext()).isTrue();
    }
}
