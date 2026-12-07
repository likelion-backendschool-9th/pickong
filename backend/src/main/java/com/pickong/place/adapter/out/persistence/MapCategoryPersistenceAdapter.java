package com.pickong.place.adapter.out.persistence;

import com.pickong.place.application.port.out.MapCategoryPersistencePort;
import com.pickong.place.domain.model.MapCategoryChips;
import com.pickong.place.domain.model.MapCategoryChips.CategoryDefault;
import com.pickong.place.domain.model.MapCategoryChips.SavedChip;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 회원별 지도 카테고리 칩 설정.
 * <ul>
 *   <li>place_categories: 카테고리 목록과 기본 칩 순서 (읽기만)</li>
 *   <li>user_map_category_settings: 회원이 고른 보이기 여부 · 순서. 행이 없으면 기본값</li>
 * </ul>
 */
@Component
public class MapCategoryPersistenceAdapter implements MapCategoryPersistencePort {

    private static final String SELECT_CATEGORIES =
            "SELECT code, default_chip_position FROM place_categories ORDER BY code";

    private static final String SELECT_SAVED =
            "SELECT category, is_visible, position FROM user_map_category_settings WHERE user_id = ?";

    private final JdbcTemplate jdbc;

    public MapCategoryPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public MapCategoryChips findByUserId(long userId) {
        List<CategoryDefault> categories = jdbc.query(SELECT_CATEGORIES, (rs, rowNum) -> new CategoryDefault(
                rs.getString("code"), rs.getObject("default_chip_position", Integer.class)));
        List<SavedChip> saved = jdbc.query(SELECT_SAVED, (rs, rowNum) -> new SavedChip(
                rs.getString("category"), rs.getBoolean("is_visible"), rs.getInt("position")), userId);
        return MapCategoryChips.restore(categories, saved);
    }
}
