package com.pickong.place.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceSummary;
import com.pickong.place.application.port.in.AdminPlaceQueryUseCase;
import com.pickong.place.application.port.out.AdminPlaceQueryPort;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminPlaceQueryService implements AdminPlaceQueryUseCase {

    private final AdminPlaceQueryPort places;

    public AdminPlaceQueryService(AdminPlaceQueryPort places) {
        this.places = places;
    }

    @Override
    public List<AdminPlaceSummary> list() {
        return places.findActivePublicPlaces();
    }

    @Override
    public AdminPlaceDetail get(UUID placeId) {
        return places.findActivePublicPlace(placeId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
    }
}
