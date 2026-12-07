package com.pickong.place.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.Arrays;

import com.pickong.place.domain.model.MapCategoryChips.CategoryDefault;
import com.pickong.place.domain.model.MapCategoryChips.SavedChip;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MapCategoryChipsTest {

    /** place_categories처럼 코드 순서로 오고, 기본 순서가 없는(null) 카테고리는 기본으로 숨김 */
    private static final List<CategoryDefault> CATEGORIES = List.of(
            new CategoryDefault("CAFE", 0),
            new CategoryDefault("ETC", null),
            new CategoryDefault("PARK", 2),
            new CategoryDefault("RESTAURANT", 1),
            new CategoryDefault("STATION", null));

    @Test
    @DisplayName("저장한 행이 없으면 기본 순서가 있는 카테고리를 그 순서대로")
    void defaults() {
        assertThat(MapCategoryChips.restore(CATEGORIES, List.of()).visible())
                .containsExactly("CAFE", "RESTAURANT", "PARK");
    }

    @Test
    @DisplayName("저장한 행이 있으면 보이는 것만 position 순서대로")
    void savedVisibleInOrder() {
        List<SavedChip> saved = List.of(
                new SavedChip("CAFE", true, 2),
                new SavedChip("STATION", true, 0),
                new SavedChip("RESTAURANT", false, 1),
                new SavedChip("PARK", true, 3));

        assertThat(MapCategoryChips.restore(CATEGORIES, saved).visible())
                .containsExactly("STATION", "CAFE", "PARK");
    }

    @Test
    @DisplayName("모두 숨겼으면 기본값이 아니라 빈 목록")
    void allHidden() {
        List<SavedChip> saved = List.of(new SavedChip("CAFE", false, 0), new SavedChip("RESTAURANT", false, 1));

        assertThat(MapCategoryChips.restore(CATEGORIES, saved).visible()).isEmpty();
    }

    @Test
    @DisplayName("저장한 뒤 생긴 카테고리는 숨김으로 보고, 목록에 없는 카테고리 행은 건너뛴다")
    void newAndUnknownCategories() {
        List<SavedChip> saved = List.of(new SavedChip("REMOVED", true, 0), new SavedChip("CAFE", true, 1));

        // PARK · RESTAURANT는 기본으로 보이는 카테고리지만, 저장한 행이 없으므로 보이지 않습니다.
        assertThat(MapCategoryChips.restore(CATEGORIES, saved).visible()).containsExactly("CAFE");
    }

    @Test
    @DisplayName("replace: 보낸 카테고리는 보낸 순서로 보이고, 나머지는 숨김으로 그 뒤에 코드 순서대로 저장한다")
    void replaceSavesAllCategories() {
        MapCategoryChips chips = MapCategoryChips.replace(CATEGORIES, List.of("STATION", "CAFE"));

        assertThat(chips.visible()).containsExactly("STATION", "CAFE");
        assertThat(chips.toSavedChips()).containsExactly(
                new SavedChip("STATION", true, 0),
                new SavedChip("CAFE", true, 1),
                new SavedChip("ETC", false, 2),
                new SavedChip("PARK", false, 3),
                new SavedChip("RESTAURANT", false, 4));
    }

    @Test
    @DisplayName("replace: 빈 목록이면 모두 숨김 행으로 저장하고, 다시 읽어도 기본값이 아니라 빈 목록")
    void replaceWithEmptyHidesAll() {
        MapCategoryChips chips = MapCategoryChips.replace(CATEGORIES, List.of());

        assertThat(chips.visible()).isEmpty();
        assertThat(chips.toSavedChips()).hasSize(CATEGORIES.size()).noneMatch(SavedChip::visible);
        assertThat(MapCategoryChips.restore(CATEGORIES, chips.toSavedChips()).visible()).isEmpty();
    }

    @Test
    @DisplayName("replace로 저장한 행을 다시 읽으면 같은 순서")
    void replaceThenRestore() {
        MapCategoryChips chips = MapCategoryChips.replace(CATEGORIES, List.of("PARK", "ETC", "CAFE"));

        assertThat(MapCategoryChips.restore(CATEGORIES, chips.toSavedChips()).visible())
                .containsExactly("PARK", "ETC", "CAFE");
    }

    @Test
    @DisplayName("replace: 목록이 없거나 null · 모르는 코드 · 소문자 · 중복이 있으면 INVALID_MAP_CATEGORIES")
    void replaceRejectsInvalid() {
        List<List<String>> invalid = List.of(
                Arrays.asList("CAFE", null),
                List.of("CAFE", "UNKNOWN"),
                List.of("cafe"),
                List.of("CAFE", "PARK", "CAFE"));
        for (List<String> requested : invalid) {
            assertThatThrownBy(() -> MapCategoryChips.replace(CATEGORIES, requested))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(PlaceErrorCode.INVALID_MAP_CATEGORIES));
        }
        assertThatThrownBy(() -> MapCategoryChips.replace(CATEGORIES, null)).isInstanceOf(BusinessException.class);
    }
}
