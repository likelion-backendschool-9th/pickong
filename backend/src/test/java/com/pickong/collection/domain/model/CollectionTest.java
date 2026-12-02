package com.pickong.collection.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** 컬렉션 만들기 규칙: 제목 · 설명 글자 수, 공백 정리, 기본 상태 */
class CollectionTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-02T10:00:00+09:00");

    private static Collection create(String title, String description) {
        return Collection.create(7L, title, description, Visibility.PRIVATE, PinColor.LIME, NOW);
    }

    @Test
    @DisplayName("새 컬렉션: 공개 id를 만들고, 장소 0곳 · 무료 · 탐색 노출(ERD 기본값) · 표지 · 핀 아이콘 없음")
    void createsEmptyFreeCollection() {
        Collection c = Collection.create(7L, "  성수 카페  ", "  조용한 곳  ", Visibility.FOLLOWERS, PinColor.GREEN, NOW);

        assertThat(c.getId()).isNull();
        assertThat(c.getPublicId()).isNotNull();
        assertThat(c.getOwnerId()).isEqualTo(7L);
        assertThat(c.getTitle()).isEqualTo("성수 카페");
        assertThat(c.getDescription()).isEqualTo("조용한 곳");
        assertThat(c.getVisibility()).isEqualTo(Visibility.FOLLOWERS);
        assertThat(c.getPinColor()).isEqualTo(PinColor.GREEN);
        assertThat(c.getPlaceCount()).isZero();
        assertThat(c.getPrice()).isNull();
        assertThat(c.isListed()).isTrue();
        assertThat(c.getCoverMediaId()).isNull();
        assertThat(c.getPinIcon()).isNull();
        assertThat(c.getPlaces()).isEmpty();
        assertThat(c.getCreatedAt()).isEqualTo(NOW);
        assertThat(c.getUpdatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "\n\t"})
    @DisplayName("제목이 없거나 공백뿐이면 400 NO_TITLE")
    void titleRequired(String title) {
        assertThatThrownBy(() -> create(title, null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.NO_TITLE);
    }

    @Test
    @DisplayName("제목은 30자(코드 포인트)까지, 넘으면 400 TITLE_TOO_LONG")
    void titleLength() {
        assertThat(create("가".repeat(30), null).getTitle()).hasSize(30);
        // 이모지는 UTF-16 두 칸이지만 한 글자로 셈
        assertThat(create("😀".repeat(30), null).getTitle()).isEqualTo("😀".repeat(30));

        assertThatThrownBy(() -> create("가".repeat(31), null))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.TITLE_TOO_LONG);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    @DisplayName("설명이 없거나 공백뿐이면 null로 저장")
    void blankDescriptionIsNull(String description) {
        assertThat(create("제목", description).getDescription()).isNull();
    }

    @Test
    @DisplayName("설명은 200자까지, 넘으면 400 DESCRIPTION_TOO_LONG")
    void descriptionLength() {
        assertThat(create("제목", "가".repeat(200)).getDescription()).hasSize(200);

        assertThatThrownBy(() -> create("제목", "가".repeat(201)))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.DESCRIPTION_TOO_LONG);
    }

    @Test
    @DisplayName("핀 색: null이면 GREEN (ERD 기본값), 모르는 값은 400 INVALID_PIN_COLOR")
    void pinStyle() {
        assertThat(PinColor.fromNullable(null)).isEqualTo(PinColor.GREEN);
        assertThat(PinColor.fromNullable("BROWN")).isEqualTo(PinColor.BROWN);

        assertThatThrownBy(() -> PinColor.fromNullable("lime"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.INVALID_PIN_COLOR);
    }
}
