package com.pickong.place.domain.model;

import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 회원 한 명의 내 지도 카테고리 칩 설정: 보이는 카테고리를 순서대로.
 * <p>카테고리 목록과 기본값(기본으로 보일 칩과 순서)은 DB(place_categories)가 정하고, 이 모델은 받은 목록을 그대로 씁니다.
 * Spring · JPA · HTTP에 의존하지 않습니다.
 */
public final class MapCategoryChips {

    private final List<String> visible;

    private MapCategoryChips(List<String> visible) {
        this.visible = visible;
    }

    /**
     * 카테고리 하나와 기본 칩 순서 (place_categories 한 행).
     *
     * @param defaultPosition 기본값에서의 순서. null이면 기본으로 숨김
     */
    public record CategoryDefault(String category, Integer defaultPosition) {
    }

    /** 회원이 저장한 칩 하나 (user_map_category_settings 한 행) */
    public record SavedChip(String category, boolean visible, int position) {
    }

    /**
     * 저장해 둔 값으로 설정을 만듭니다.
     * <ul>
     *   <li>저장한 행이 하나도 없으면 기본값: 기본 순서가 있는 카테고리를 그 순서대로</li>
     *   <li>있으면 보이는 행만 순서대로. 모두 숨겼으면 빈 목록입니다</li>
     *   <li>저장한 뒤에 생긴 카테고리(행 없음)는 숨김으로 보고, 카테고리 목록에 없는 행은 건너뜁니다</li>
     * </ul>
     *
     * @param categories 모든 카테고리와 기본 칩 순서
     * @param saved      회원이 저장한 칩
     */
    public static MapCategoryChips restore(List<CategoryDefault> categories, List<SavedChip> saved) {
        if (saved.isEmpty()) {
            return new MapCategoryChips(categories.stream()
                    .filter(c -> c.defaultPosition() != null)
                    .sorted(Comparator.comparingInt(CategoryDefault::defaultPosition))
                    .map(CategoryDefault::category)
                    .toList());
        }
        Set<String> known = categories.stream().map(CategoryDefault::category).collect(Collectors.toSet());
        return new MapCategoryChips(saved.stream()
                .filter(c -> c.visible() && known.contains(c.category()))
                .sorted(Comparator.comparingInt(SavedChip::position))
                .map(SavedChip::category)
                .toList());
    }

    /** 보이는 카테고리 코드, 칩 순서대로 */
    public List<String> visible() {
        return visible;
    }
}
