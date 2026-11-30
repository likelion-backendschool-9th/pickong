package com.pickong.savedplace.application.service;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.port.in.PublicPlaceDetailUseCase;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import com.pickong.savedplace.application.port.in.MemberPlaceDetailUseCase;
import com.pickong.savedplace.application.port.out.SavedPlaceQueryPort;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MemberPlaceDetailService implements MemberPlaceDetailUseCase {
    private final PublicPlaceDetailUseCase places;
    private final SavedPlaceQueryPort savedPlaces;

    public MemberPlaceDetailService(PublicPlaceDetailUseCase places, SavedPlaceQueryPort savedPlaces) {
        this.places = places;
        this.savedPlaces = savedPlaces;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail get(long memberId, UUID placeId) {
        AdminPlaceDetail place = places.get(placeId);
        return new Detail(place, savedPlaces.findByUserIdAndPlace(memberId, placeId).orElse(null));
    }
}
