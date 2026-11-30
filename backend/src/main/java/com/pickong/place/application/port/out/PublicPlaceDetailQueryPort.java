package com.pickong.place.application.port.out;

import com.pickong.place.application.dto.AdminPlaceDetail;
import java.util.Optional;
import java.util.UUID;

public interface PublicPlaceDetailQueryPort {
    Optional<AdminPlaceDetail> findActivePublicPlace(UUID placeId);
}
