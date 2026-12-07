package com.pickong.place.domain.model;

import com.pickong.common.error.BusinessException;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.place.domain.vo.SavedPinColor;
import com.pickong.place.domain.vo.SavedPinTarget;
import com.pickong.place.domain.vo.SystemPinColor;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 회원 한 명의 지도 핀 색 설정. 저장 핀은 방문 상태별, 시스템 핀은 카테고리별 팔레트 색입니다.
 * <p>항상 모든 방문 상태 · 카테고리에 색이 있습니다. 저장하지 않은 항목은 기본 색입니다.
 * 카테고리 목록과 카테고리별 기본 색은 DB(place_categories)가 정하고, 이 모델은 받은 목록을 그대로 씁니다.
 * 값을 바꾸지 않고 바뀐 새 객체를 돌려줍니다. Spring · JPA · HTTP에 의존하지 않습니다.
 */
public final class PinColors {

    /** 저장 핀 기본 색: 가고 싶은 곳은 연두, 방문 완료는 회색(다녀온 곳을 흐리게, #490) */
    private static final Map<SavedPinTarget, SavedPinColor> DEFAULT_SAVED = Collections.unmodifiableMap(new EnumMap<>(Map.of(
            SavedPinTarget.WANT_TO_GO, SavedPinColor.LIME,
            SavedPinTarget.VISITED, SavedPinColor.GRAY)));

    private final Map<SavedPinTarget, SavedPinColor> saved;
    /** 카테고리 코드 → 색. 키는 place_categories의 모든 카테고리입니다. */
    private final Map<String, SystemPinColor> system;

    private PinColors(Map<SavedPinTarget, SavedPinColor> saved, Map<String, SystemPinColor> system) {
        this.saved = saved;
        this.system = system;
    }

    /** 카테고리 하나와 그 카테고리의 기본 핀 색 (place_categories 한 행) */
    public record CategoryDefault(String category, SystemPinColor defaultColor) {
    }

    /**
     * 저장해 둔 값으로 설정을 만듭니다. 빠진 항목은 기본 색입니다.
     * <p>카테고리 목록에 없는 카테고리 행은 건너뜁니다. 지금 코드가 모르는 색은 오류로 보지 않고 기본 색을 씁니다.
     *
     * @param categories   모든 카테고리와 기본 색 (이 순서대로 응답합니다)
     * @param savedRows    방문 상태 이름 → 저장 핀 색 이름
     * @param categoryRows 카테고리 코드 → 시스템 핀 색 이름
     */
    public static PinColors restore(List<CategoryDefault> categories, Map<String, String> savedRows,
            Map<String, String> categoryRows) {
        EnumMap<SavedPinTarget, SavedPinColor> saved = new EnumMap<>(DEFAULT_SAVED);
        savedRows.forEach((target, color) -> {
            SavedPinTarget key = parseOrNull(SavedPinTarget.class, target);
            SavedPinColor value = parseOrNull(SavedPinColor.class, color);
            if (key != null && value != null) {
                saved.put(key, value);
            }
        });
        Map<String, SystemPinColor> system = new LinkedHashMap<>();
        for (CategoryDefault category : categories) {
            SystemPinColor chosen = parseOrNull(SystemPinColor.class, categoryRows.get(category.category()));
            system.put(category.category(), chosen != null ? chosen : category.defaultColor());
        }
        return new PinColors(Collections.unmodifiableMap(saved), Collections.unmodifiableMap(system));
    }

    /**
     * 저장 핀 색을 바꿉니다. 모든 방문 상태의 색을 함께 받습니다.
     *
     * @throws BusinessException INVALID_PIN_COLORS: 빠진 상태, 모르는 상태 · 색이 있음
     */
    public PinColors withSaved(Map<String, String> colors) {
        if (colors == null || colors.size() != SavedPinTarget.values().length) {
            throw invalid();
        }
        EnumMap<SavedPinTarget, SavedPinColor> parsed = new EnumMap<>(SavedPinTarget.class);
        colors.forEach((target, color) -> parsed.put(require(SavedPinTarget.class, target), require(SavedPinColor.class, color)));
        // 크기가 같고 키가 서로 다르므로, 여기까지 오면 모든 방문 상태가 있습니다.
        return new PinColors(Collections.unmodifiableMap(parsed), system);
    }

    /**
     * 시스템 핀 색을 바꿉니다. 모든 카테고리의 색을 함께 받습니다. 두 카테고리가 같은 색이어도 됩니다.
     *
     * @throws BusinessException INVALID_PIN_COLORS: 빠진 카테고리, 모르는 카테고리 · 색이 있음
     */
    public PinColors withSystem(Map<String, String> colors) {
        if (colors == null || colors.size() != system.size() || !system.keySet().containsAll(colors.keySet())) {
            throw invalid();
        }
        Map<String, SystemPinColor> parsed = new LinkedHashMap<>();
        // 응답 순서를 카테고리 목록 순서로 유지합니다.
        system.keySet().forEach(category -> parsed.put(category, require(SystemPinColor.class, colors.get(category))));
        return new PinColors(saved, Collections.unmodifiableMap(parsed));
    }

    /** 방문 상태 순서(WANT_TO_GO, VISITED)의 읽기 전용 맵 */
    public Map<SavedPinTarget, SavedPinColor> saved() {
        return saved;
    }

    /** 카테고리 목록 순서의 읽기 전용 맵 (카테고리 코드 → 색) */
    public Map<String, SystemPinColor> system() {
        return system;
    }

    private static <E extends Enum<E>> E require(Class<E> type, String name) {
        E value = parseOrNull(type, name);
        if (value == null) {
            throw invalid();
        }
        return value;
    }

    private static <E extends Enum<E>> E parseOrNull(Class<E> type, String name) {
        if (name == null) {
            return null;
        }
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(PlaceErrorCode.INVALID_PIN_COLORS);
    }
}
