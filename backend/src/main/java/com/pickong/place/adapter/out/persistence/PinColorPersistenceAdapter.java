package com.pickong.place.adapter.out.persistence;

import com.pickong.place.application.port.out.PinColorPersistencePort;
import com.pickong.place.domain.model.PinColors;
import com.pickong.place.domain.model.PinColors.CategoryDefault;
import com.pickong.place.domain.vo.SavedPinColor;
import com.pickong.place.domain.vo.SavedPinTarget;
import com.pickong.place.domain.vo.SystemPinColor;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 회원별 핀 색 설정.
 * <ul>
 *   <li>place_categories: 카테고리 목록과 카테고리별 기본 색 (읽기만)</li>
 *   <li>user_category_pin_colors: 회원이 고른 카테고리 핀 색. 행이 없으면 기본 색</li>
 *   <li>user_saved_pin_colors: 회원이 고른 저장 핀 색. 행이 없으면 기본 색</li>
 * </ul>
 * 저장은 보낸 항목을 모두 upsert합니다. 같은 회원의 요청이 동시에 와도 기본 키 충돌이 나지 않습니다.
 */
@Component
public class PinColorPersistenceAdapter implements PinColorPersistencePort {

    private static final String SELECT_CATEGORIES =
            "SELECT code, default_pin_color FROM place_categories ORDER BY code";

    private static final String UPSERT_CATEGORY = """
            INSERT INTO user_category_pin_colors (user_id, category, pin_color, updated_at)
            VALUES (?, ?, ?, now())
            ON CONFLICT (user_id, category)
            DO UPDATE SET pin_color = EXCLUDED.pin_color, updated_at = EXCLUDED.updated_at
             WHERE user_category_pin_colors.pin_color <> EXCLUDED.pin_color
            """;

    private static final String UPSERT_SAVED = """
            INSERT INTO user_saved_pin_colors (user_id, visit_status, pin_color, updated_at)
            VALUES (?, ?, ?, now())
            ON CONFLICT (user_id, visit_status)
            DO UPDATE SET pin_color = EXCLUDED.pin_color, updated_at = EXCLUDED.updated_at
             WHERE user_saved_pin_colors.pin_color <> EXCLUDED.pin_color
            """;

    private final JdbcTemplate jdbc;

    public PinColorPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PinColors findByUserId(long userId) {
        // default_pin_color는 DB CHECK로 팔레트 값만 들어 있습니다.
        List<CategoryDefault> categories = jdbc.query(SELECT_CATEGORIES, (rs, rowNum) -> new CategoryDefault(
                rs.getString("code"), SystemPinColor.valueOf(rs.getString("default_pin_color"))));
        return PinColors.restore(categories,
                rows("SELECT visit_status AS target, pin_color FROM user_saved_pin_colors WHERE user_id = ?", userId),
                rows("SELECT category AS target, pin_color FROM user_category_pin_colors WHERE user_id = ?", userId));
    }

    @Override
    public void saveSaved(long userId, Map<SavedPinTarget, SavedPinColor> colors) {
        List<Object[]> rows = new ArrayList<>();
        colors.forEach((target, color) -> rows.add(new Object[] {userId, target.name(), color.name()}));
        jdbc.batchUpdate(UPSERT_SAVED, rows);
    }

    @Override
    public void saveSystem(long userId, Map<String, SystemPinColor> colors) {
        List<Object[]> rows = new ArrayList<>();
        colors.forEach((category, color) -> rows.add(new Object[] {userId, category, color.name()}));
        jdbc.batchUpdate(UPSERT_CATEGORY, rows);
    }

    @Override
    public void deleteByUserId(long userId) {
        jdbc.update("DELETE FROM user_saved_pin_colors WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM user_category_pin_colors WHERE user_id = ?", userId);
    }

    /** 대상(방문 상태 · 카테고리) → 색 이름 */
    private Map<String, String> rows(String sql, long userId) {
        Map<String, String> result = new HashMap<>();
        jdbc.query(sql, rs -> {
            result.put(rs.getString("target"), rs.getString("pin_color"));
        }, userId);
        return result;
    }
}
