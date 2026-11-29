package com.pickong.place.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.place.application.port.in.PublicPlaceDetailUseCase;
import com.pickong.place.application.port.out.AdminPlaceQueryPort;
import com.pickong.place.domain.PlaceErrorCode;
import com.pickong.savedplace.application.port.in.SavedPlaceQueryUseCase;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicPlaceDetailService implements PublicPlaceDetailUseCase {
    private final AdminPlaceQueryPort places;
    private final SavedPlaceQueryUseCase savedPlaces;

    public PublicPlaceDetailService(AdminPlaceQueryPort places, SavedPlaceQueryUseCase savedPlaces) {
        this.places = places;
        this.savedPlaces = savedPlaces;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail get(long viewerId, UUID placeId) {
        var place = places.findActivePublicPlace(placeId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
        return new Detail(place, savedPlaces.isSaved(viewerId, placeId));
    }
}
