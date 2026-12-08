package com.pickong.place.adapter.out.persistence;

import com.pickong.place.application.port.out.MapCategoryPersistencePort;
import com.pickong.place.domain.model.MapCategoryChips;
import com.pickong.place.domain.model.MapCategoryChips.CategoryDefault;
import com.pickong.place.domain.model.MapCategoryChips.SavedChip;
import java.util.Comparator;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 회원별 지도 카테고리 칩 설정.
 * <ul>
 *   <li>place_categories: 카테고리 목록과 기본 칩 순서 (읽기만)</li>
 *   <li>user_map_category_settings: 회원이 고른 보이기 여부 · 순서. 행이 없으면 기본값</li>
 * </ul>
 * 저장은 모든 카테고리를 upsert합니다. 같은 회원의 요청이 동시에 와도 기본 키 충돌이 없고, 항상 카테고리 코드 순서로
 * 행을 잠그므로 서로 기다리다 막히지(교착) 않습니다. 순서를 바꾸는 중간에 position이 겹치는 것은 지연 UNIQUE가 커밋 때만 확인합니다.
 */
@Component
public class MapCategoryPersistenceAdapter implements MapCategoryPersistencePort {

    private static final String SELECT_CATEGORIES =
            "SELECT code, default_chip_position FROM place_categories ORDER BY code";

    private static final String SELECT_SAVED =
            "SELECT category, is_visible, position FROM user_map_category_settings WHERE user_id = ?";

    private static final String UPSERT = """
            INSERT INTO user_map_category_settings (user_id, category, is_visible, position, updated_at)
            VALUES (?, ?, ?, ?, now())
            ON CONFLICT (user_id, category)
            DO UPDATE SET is_visible = EXCLUDED.is_visible, position = EXCLUDED.position, updated_at = EXCLUDED.updated_at
             WHERE (user_map_category_settings.is_visible, user_map_category_settings.position)
                   IS DISTINCT FROM (EXCLUDED.is_visible, EXCLUDED.position)
            """;

    private final JdbcTemplate jdbc;

    public MapCategoryPersistenceAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<CategoryDefault> findCategories() {
        return jdbc.query(SELECT_CATEGORIES, (rs, rowNum) -> new CategoryDefault(
                rs.getString("code"), rs.getObject("default_chip_position", Integer.class)));
    }

    @Override
    public MapCategoryChips findByUserId(long userId) {
        List<SavedChip> saved = jdbc.query(SELECT_SAVED, (rs, rowNum) -> new SavedChip(
                rs.getString("category"), rs.getBoolean("is_visible"), rs.getInt("position")), userId);
        return MapCategoryChips.restore(findCategories(), saved);
    }

    @Override
    public void save(long userId, MapCategoryChips chips) {
        List<Object[]> rows = chips.toSavedChips().stream()
                .sorted(Comparator.comparing(SavedChip::category))
                .map(c -> new Object[] {userId, c.category(), c.visible(), c.position()})
                .toList();
        jdbc.batchUpdate(UPSERT, rows);
    }

    @Override
    public void deleteByUserId(long userId) {
        jdbc.update("DELETE FROM user_map_category_settings WHERE user_id = ?", userId);
    }
}
