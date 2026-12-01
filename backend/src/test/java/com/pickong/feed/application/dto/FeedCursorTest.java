package com.pickong.feed.application.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FeedCursorTest {

    private static final UUID ID = UUID.fromString("970e98b3-05c6-4058-91ce-382599a5bd09");

    @Test
    @DisplayName("encode → decode하면 같은 위치 (마이크로초까지, 시간대는 UTC로 맞춤)")
    void roundTrip() {
        FeedCursor cursor = new FeedCursor(OffsetDateTime.of(2026, 12, 1, 11, 42, 58, 396_072_000, ZoneOffset.ofHours(9)), ID);

        FeedCursor decoded = FeedCursor.decode(cursor.encode());

        assertThat(decoded.publicId()).isEqualTo(ID);
        assertThat(decoded.createdAt().toInstant()).isEqualTo(cursor.createdAt().toInstant());
        assertThat(decoded.createdAt().getOffset()).isEqualTo(ZoneOffset.UTC);
    }

    @Test
    @DisplayName("1970년 이전 시각도 그대로 돌아옴 (음수 마이크로초)")
    void beforeEpoch() {
        FeedCursor cursor = new FeedCursor(OffsetDateTime.of(1969, 12, 31, 23, 59, 59, 500_000_000, ZoneOffset.UTC), ID);

        assertThat(FeedCursor.decode(cursor.encode()).createdAt().toInstant()).isEqualTo(cursor.createdAt().toInstant());
    }

    @Test
    @DisplayName("밖으로 나가는 문자열은 base64url이라 URL에 그대로 쓸 수 있고 '=' · '+' · '/'가 없음")
    void urlSafe() {
        String encoded = new FeedCursor(OffsetDateTime.now(ZoneOffset.UTC), ID).encode();

        assertThat(encoded).matches("[A-Za-z0-9_-]+");
    }

    @Test
    @DisplayName("없거나 빈 cursor는 첫 페이지(null)")
    void blankIsFirstPage() {
        assertThat(FeedCursor.decode(null)).isNull();
        assertThat(FeedCursor.decode("")).isNull();
        assertThat(FeedCursor.decode("  ")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"123", "!!!", "bm90LWEtY3Vyc29y"})
    @DisplayName("예전 숫자 cursor · base64가 아닌 값 · 구분자가 없는 값은 400 INVALID_CURSOR")
    void invalid(String raw) {
        assertThatThrownBy(() -> FeedCursor.decode(raw))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("cursor");
    }

    @Test
    @DisplayName("시각이 숫자가 아니거나 UUID 형식이 아니면 400 INVALID_CURSOR")
    void invalidParts() {
        assertThatThrownBy(() -> FeedCursor.decode(encode("abc_" + ID))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FeedCursor.decode(encode("1764556978396072_not-a-uuid"))).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> FeedCursor.decode(encode("_" + ID))).isInstanceOf(BusinessException.class);
    }

    private static String encode(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
