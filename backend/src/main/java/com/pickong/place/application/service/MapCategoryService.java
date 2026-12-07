package com.pickong.place.application.service;

import com.pickong.place.application.dto.MapCategoriesResult;
import com.pickong.place.application.port.in.MapCategoryUseCase;
import com.pickong.place.application.port.out.MapCategoryPersistencePort;
import com.pickong.place.domain.model.MapCategoryChips;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MapCategoryService implements MapCategoryUseCase {

    private final MapCategoryPersistencePort mapCategories;

    public MapCategoryService(MapCategoryPersistencePort mapCategories) {
        this.mapCategories = mapCategories;
    }

    @Override
    public MapCategoriesResult get(long userId) {
        return MapCategoriesResult.from(mapCategories.findByUserId(userId));
    }

    @Override
    @Transactional
    public MapCategoriesResult replace(long userId, List<String> categories) {
        // 먼저 검증해, 잘못된 요청이면 아무것도 저장하지 않습니다.
        MapCategoryChips next = MapCategoryChips.replace(mapCategories.findCategories(), categories);
        mapCategories.save(userId, next);
        return MapCategoriesResult.from(next);
    }

    @Override
    @Transactional
    public void deleteAllOf(long userId) {
        mapCategories.deleteByUserId(userId);
    }
}
