package com.pickong.place.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 회원 한 명의 내 지도 카테고리 칩 설정: 보이는 카테고리를 순서대로, 나머지는 숨김.
 * <p>카테고리 목록과 기본값(기본으로 보일 칩과 순서)은 DB(place_categories)가 정하고, 이 모델은 받은 목록을 그대로 씁니다.
 * 값을 바꾸지 않고 새 객체를 만듭니다. Spring · JPA · HTTP에 의존하지 않습니다.
 */
public final class MapCategoryChips {

    /** 보이는 카테고리, 칩 순서대로 */
    private final List<String> visible;
    /** 숨긴 카테고리, 코드 순서대로 */
    private final List<String> hidden;

    private MapCategoryChips(List<String> visible, List<String> hidden) {
        this.visible = List.copyOf(visible);
        this.hidden = List.copyOf(hidden);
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
            return of(categories, categories.stream()
                    .filter(c -> c.defaultPosition() != null)
                    .sorted(Comparator.comparingInt(CategoryDefault::defaultPosition))
                    .map(CategoryDefault::category)
                    .toList());
        }
        Set<String> known = codes(categories);
        return of(categories, saved.stream()
                .filter(c -> c.visible() && known.contains(c.category()))
                .sorted(Comparator.comparingInt(SavedChip::position))
                .map(SavedChip::category)
                .toList());
    }

    /**
     * 보일 카테고리를 순서대로 받아 새 설정을 만듭니다. 보내지 않은 카테고리는 숨김이고, 빈 목록이면 모두 숨김입니다.
     *
     * @param categories 모든 카테고리
     * @param requested  보일 카테고리 코드, 칩 순서대로
     * @throws BusinessException INVALID_MAP_CATEGORIES: 목록이 없음, null · 모르는 코드(대소문자까지 같아야 함) · 중복이 있음
     */
    public static MapCategoryChips replace(List<CategoryDefault> categories, List<String> requested) {
        if (requested == null) {
            throw new BusinessException(PlaceErrorCode.INVALID_MAP_CATEGORIES);
        }
        Set<String> known = codes(categories);
        Set<String> seen = new HashSet<>();
        for (String category : requested) {
            if (category == null || !known.contains(category) || !seen.add(category)) {
                throw new BusinessException(PlaceErrorCode.INVALID_MAP_CATEGORIES);
            }
        }
        return of(categories, requested);
    }

    private static MapCategoryChips of(List<CategoryDefault> categories, List<String> visible) {
        Set<String> shown = Set.copyOf(visible);
        List<String> hidden = categories.stream()
                .map(CategoryDefault::category)
                .filter(c -> !shown.contains(c))
                .sorted()
                .toList();
        return new MapCategoryChips(visible, hidden);
    }

    private static Set<String> codes(List<CategoryDefault> categories) {
        return categories.stream().map(CategoryDefault::category).collect(Collectors.toSet());
    }

    /** 보이는 카테고리 코드, 칩 순서대로 */
    public List<String> visible() {
        return visible;
    }

    /**
     * 저장할 행: 모든 카테고리. 보이는 칩이 0부터 칩 순서대로, 숨긴 칩은 그 뒤에 코드 순서대로 이어집니다.
     * 숨긴 칩도 행으로 남겨야 ‘모두 숨김’이 ‘저장 안 함’(기본값)과 구분됩니다.
     */
    public List<SavedChip> toSavedChips() {
        List<SavedChip> rows = new ArrayList<>(visible.size() + hidden.size());
        for (String category : visible) {
            rows.add(new SavedChip(category, true, rows.size()));
        }
        for (String category : hidden) {
            rows.add(new SavedChip(category, false, rows.size()));
        }
        return rows;
    }
}
