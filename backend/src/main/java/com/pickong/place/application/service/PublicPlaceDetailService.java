package com.pickong.place.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.port.in.PublicPlaceDetailUseCase;
import com.pickong.place.application.port.out.PublicPlaceDetailQueryPort;
import com.pickong.place.domain.PlaceErrorCode;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicPlaceDetailService implements PublicPlaceDetailUseCase {

    private final PublicPlaceDetailQueryPort places;

    public PublicPlaceDetailService(PublicPlaceDetailQueryPort places) {
        this.places = places;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminPlaceDetail get(UUID placeId) {
        return places.findActivePublicPlace(placeId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminPlaceDetail getVisibleTo(long viewerId, UUID placeId) {
        return places.findActivePlaceVisibleTo(placeId, viewerId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public AdminPlaceDetail getActive(UUID placeId) {
        return places.findActivePlace(placeId)
                .orElseThrow(() -> new BusinessException(PlaceErrorCode.PLACE_NOT_FOUND));
    }
}
