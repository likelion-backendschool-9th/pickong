package com.pickong.place.application.service;

import com.pickong.place.application.dto.MapCategoriesResult;
import com.pickong.place.application.port.in.MapCategoryUseCase;
import com.pickong.place.application.port.out.MapCategoryPersistencePort;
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
}
