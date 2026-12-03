package com.pickong.collection.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 컬렉션 수정(보낸 값만 변경) · 삭제 규칙 (#286) */
class CollectionUpdateTest {

    private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-11-01T10:00:00+09:00");
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-02T10:00:00+09:00");

    private static Collection existing() {
        return existing(null);
    }

    private static Collection existing(OffsetDateTime hiddenAt) {
        return Collection.builder()
                .id(1L)
                .publicId(UUID.randomUUID())
                .ownerId(7L)
                .title("성수 카페")
                .description("조용한 곳")
                .visibility(Visibility.PRIVATE)
                .listed(true)
                .pinColor(PinColor.GREEN)
                .pinIcon("coffee")
                .price(null)
                .placeCount(3)
                .hiddenAt(hiddenAt)
                .createdAt(CREATED)
                .updatedAt(CREATED)
                .build();
    }

    @Test
    @DisplayName("보낸 값을 모두 바꾸고 수정 시각을 남긴다 (공백 정리 포함)")
    void updatesEverySentField() {
        Collection c = existing();

        c.update(false, "  제주 노을  ", "  바다 보이는 곳  ", Visibility.PUBLIC, PinColor.BROWN, "  sunset  ", NOW);

        assertThat(c.isListed()).isFalse();
        assertThat(c.getTitle()).isEqualTo("제주 노을");
        assertThat(c.getDescription()).isEqualTo("바다 보이는 곳");
        assertThat(c.getVisibility()).isEqualTo(Visibility.PUBLIC);
        assertThat(c.getPinColor()).isEqualTo(PinColor.BROWN);
        assertThat(c.getPinIcon()).isEqualTo("sunset");
        assertThat(c.getUpdatedAt()).isEqualTo(NOW);
        assertThat(c.getCreatedAt()).isEqualTo(CREATED);
    }

    @Test
    @DisplayName("null로 보낸 값은 그대로 둔다 (아무것도 안 보내도 수정 시각만 바뀜)")
    void keepsNullFields() {
        Collection c = existing();

        c.update(null, null, null, null, null, null, NOW);

        assertThat(c.isListed()).isTrue();
        assertThat(c.getTitle()).isEqualTo("성수 카페");
        assertThat(c.getDescription()).isEqualTo("조용한 곳");
        assertThat(c.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(c.getPinColor()).isEqualTo(PinColor.GREEN);
        assertThat(c.getPinIcon()).isEqualTo("coffee");
        assertThat(c.getUpdatedAt()).isEqualTo(NOW);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    @DisplayName("설명 · 핀 아이콘은 빈 문자열(공백뿐 포함)을 보내면 지운다")
    void blankClearsDescriptionAndIcon(String blank) {
        Collection c = existing();

        c.update(null, null, blank, null, null, blank, NOW);

        assertThat(c.getDescription()).isNull();
        assertThat(c.getPinIcon()).isNull();
    }

    @Test
    @DisplayName("제목은 지울 수 없다: 빈 제목은 400 NO_TITLE")
    void titleCannotBeBlank() {
        assertThatThrownBy(() -> existing().update(null, "  ", null, null, null, null, NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.NO_TITLE);
    }

    @Test
    @DisplayName("글자 수 확인은 생성과 같다: 제목 30자 · 설명 200자 · 핀 아이콘 30자")
    void lengthLimits() {
        assertThatThrownBy(() -> existing().update(null, "가".repeat(31), null, null, null, null, NOW))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.TITLE_TOO_LONG);
        assertThatThrownBy(() -> existing().update(null, null, "가".repeat(201), null, null, null, NOW))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.DESCRIPTION_TOO_LONG);
        assertThatThrownBy(() -> existing().update(null, null, null, null, null, "a".repeat(31), NOW))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.PIN_ICON_TOO_LONG);

        Collection c = existing();
        c.update(null, null, null, null, null, "a".repeat(30), NOW);
        assertThat(c.getPinIcon()).hasSize(30);
    }

    @Test
    @DisplayName("하나라도 확인에 실패하면 아무것도 바뀌지 않는다")
    void failedUpdateChangesNothing() {
        Collection c = existing();

        assertThatThrownBy(() -> c.update(false, "새 제목", "새 설명", Visibility.PUBLIC, PinColor.LIME,
                "a".repeat(31), NOW))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.PIN_ICON_TOO_LONG);

        assertThat(c.isListed()).isTrue();
        assertThat(c.getTitle()).isEqualTo("성수 카페");
        assertThat(c.getDescription()).isEqualTo("조용한 곳");
        assertThat(c.getVisibility()).isEqualTo(Visibility.PRIVATE);
        assertThat(c.getPinColor()).isEqualTo(PinColor.GREEN);
        assertThat(c.getPinIcon()).isEqualTo("coffee");
        assertThat(c.getUpdatedAt()).isEqualTo(CREATED);
    }

    @Test
    @DisplayName("관리자가 숨긴 컬렉션은 소유자도 수정할 수 없다 (400 COLLECTION_HIDDEN)")
    void hiddenCannotBeUpdated() {
        Collection c = existing(CREATED);

        assertThatThrownBy(() -> c.update(null, "새 제목", null, null, null, null, NOW))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_HIDDEN);
        assertThat(c.getTitle()).isEqualTo("성수 카페");
    }

    @Test
    @DisplayName("삭제는 삭제 · 수정 시각만 남기고, 숨긴 컬렉션도 지울 수 있다")
    void delete() {
        Collection hidden = existing(CREATED);

        hidden.delete(NOW);

        assertThat(hidden.getDeletedAt()).isEqualTo(NOW);
        assertThat(hidden.getUpdatedAt()).isEqualTo(NOW);
        assertThat(hidden.getTitle()).isEqualTo("성수 카페");
        assertThat(hidden.getPlaceCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("소유자 확인: 같은 회원만 true, 비로그인(null)은 false")
    void ownership() {
        Collection c = existing();

        assertThat(c.isOwnedBy(7L)).isTrue();
        assertThat(c.isOwnedBy(8L)).isFalse();
        assertThat(c.isOwnedBy(null)).isFalse();
    }
}
