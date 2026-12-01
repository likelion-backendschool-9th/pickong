package com.pickong.feed.application.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 예전 입력(사진 + 사진별 장소) → 장소 카드 (#308). V44 마이그레이션과 같은 규칙 */
class FeedSectionCommandTest {

    private static final UUID CAFE = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID PARK = UUID.fromString("00000000-0000-0000-0000-00000000000b");

    @Test
    @DisplayName("앞 사진과 장소가 다르면 새 카드, 같은 장소가 떨어져 다시 나오면 다른 카드 (같은 장소 두 번 허용)")
    void groupsConsecutivePlaces() {
        List<FeedSectionCommand> cards = FeedSectionCommand.fromPhotos(
                List.of(1L, 2L, 3L, 4L, 5L), Arrays.asList(null, CAFE, CAFE, PARK, CAFE));

        assertThat(cards).extracting(FeedSectionCommand::placeId).containsExactly(null, CAFE, PARK, CAFE);
        assertThat(cards).extracting(FeedSectionCommand::mediaFileIds)
                .containsExactly(List.of(1L), List.of(2L, 3L), List.of(4L), List.of(5L));
        assertThat(cards).extracting(FeedSectionCommand::content).containsOnlyNulls();
    }

    @Test
    @DisplayName("장소 목록이 짧거나 없으면 남은 사진은 장소 없음")
    void missingPlaces() {
        assertThat(FeedSectionCommand.fromPhotos(List.of(1L, 2L), null))
                .containsExactly(new FeedSectionCommand(null, null, List.of(1L, 2L)));
        assertThat(FeedSectionCommand.fromPhotos(List.of(1L, 2L), List.of(CAFE)))
                .extracting(FeedSectionCommand::placeId).containsExactly(CAFE, null);
    }

    @Test
    @DisplayName("사진이 없으면 장소 · 사진 없는 카드 하나 (사진 없이 글만 올린 게시물)")
    void noPhotos() {
        assertThat(FeedSectionCommand.fromPhotos(null, null)).containsExactly(new FeedSectionCommand(null, null, List.of()));
        assertThat(FeedSectionCommand.fromPhotos(List.of(), List.of())).hasSize(1);
    }

    @Test
    @DisplayName("모든 카드의 사진을 순서대로 이어 붙임")
    void allMediaFileIds() {
        List<FeedSectionCommand> cards = List.of(new FeedSectionCommand(CAFE, null, List.of(1L, 2L)),
                new FeedSectionCommand(null, null, List.of()), new FeedSectionCommand(PARK, null, List.of(3L)));

        assertThat(FeedSectionCommand.allMediaFileIds(cards)).containsExactly(1L, 2L, 3L);
    }
}
