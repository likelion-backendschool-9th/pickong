package com.pickong.feed.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.domain.FeedErrorCode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class RecommendedCursorTest {

    private static final FeedCursor A = new FeedCursor(OffsetDateTime.of(2026, 12, 9, 1, 2, 3, 456_000_000, ZoneOffset.UTC),
            UUID.fromString("00000000-0000-0000-0000-00000000000a"));
    private static final FeedCursor B = new FeedCursor(OffsetDateTime.of(2026, 12, 8, 1, 2, 3, 0, ZoneOffset.UTC),
            UUID.fromString("00000000-0000-0000-0000-00000000000b"));

    private static void assertInvalid(String raw) {
        assertThatThrownBy(() -> RecommendedCursor.decode(raw))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(FeedErrorCode.INVALID_CURSOR);
    }

    @Test
    @DisplayName("두 줄기 위치를 문자열로 만들었다가 그대로 되돌린다")
    void roundTrip() {
        assertThat(RecommendedCursor.decode(new RecommendedCursor(A, B).encode())).isEqualTo(new RecommendedCursor(A, B));
    }

    @Test
    @DisplayName("아직 읽지 않은 줄기는 비워 두고 되돌려도 null이다")
    void emptySide() {
        assertThat(RecommendedCursor.decode(new RecommendedCursor(null, B).encode())).isEqualTo(new RecommendedCursor(null, B));
        assertThat(RecommendedCursor.decode(new RecommendedCursor(A, null).encode())).isEqualTo(new RecommendedCursor(A, null));
    }

    @Test
    @DisplayName("없거나 빈 값이면 첫 페이지")
    void firstPage() {
        assertThat(RecommendedCursor.decode(null)).isEqualTo(RecommendedCursor.first());
        assertThat(RecommendedCursor.decode(" ")).isEqualTo(RecommendedCursor.first());
    }

    @Test
    @DisplayName("줄기가 하나이던 때의 cursor도 받아서 두 줄기가 그 글 다음부터 읽는다")
    void legacyCursor() {
        assertThat(RecommendedCursor.decode(A.encode())).isEqualTo(new RecommendedCursor(A, A));
    }

    @Test
    @DisplayName("형식이 틀리면 INVALID_CURSOR")
    void invalid() {
        assertInvalid("r.");
        assertInvalid("r.a.b.c");
        assertInvalid("r.%%%.%%%");
        assertInvalid("r." + A.encode() + ".not-a-cursor");
        assertInvalid("not-a-cursor");
    }
}
