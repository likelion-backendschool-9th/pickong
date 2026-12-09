package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.domain.model.Feed;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 추천 줄기의 다음 cursor 위치 (#602). 두 쿼리 사이에 글이 지워진 경우를 다룸 */
class FeedServiceNextPositionTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-09T12:00:00+09:00");
    private final FeedCursor previous = new FeedCursor(NOW.minusDays(1), UUID.randomUUID());

    private Feed feed(long id, int minutesAgo) {
        return Feed.builder().id(id).publicId(UUID.randomUUID()).createdAt(NOW.minusMinutes(minutesAgo)).build();
    }

    @Test
    @DisplayName("쓴 마지막 글이 있으면 그 글 다음 위치")
    void afterLastUsed() {
        Feed first = feed(1, 1);
        Feed second = feed(2, 2);
        Feed unused = feed(3, 3);
        Map<Long, Feed> byId = Map.of(1L, first, 2L, second, 3L, unused);

        assertThat(FeedService.nextPosition(byId, List.of(1L, 2L, 3L), 2, previous)).isEqualTo(FeedCursor.after(second));
    }

    @Test
    @DisplayName("쓴 마지막 글이 지워졌으면 그 앞의 살아 있는 글 다음 위치 (이미 돌려준 글이 다시 나오지 않게)")
    void lastUsedDeleted() {
        Feed first = feed(1, 1);
        Feed second = feed(2, 2);
        Map<Long, Feed> byId = Map.of(1L, first, 2L, second);

        // 3번 글은 두 쿼리 사이에 지워져 읽지 못함
        assertThat(FeedService.nextPosition(byId, List.of(1L, 2L, 3L, 4L), 3, previous)).isEqualTo(FeedCursor.after(second));
    }

    @Test
    @DisplayName("쓴 글이 모두 지워졌으면 이전 위치를 유지, 쓴 글이 없어도 이전 위치")
    void nothingReturned() {
        assertThat(FeedService.nextPosition(Map.of(), List.of(1L, 2L), 2, previous)).isEqualTo(previous);
        assertThat(FeedService.nextPosition(Map.of(), List.of(1L, 2L), 0, previous)).isEqualTo(previous);
    }
}
