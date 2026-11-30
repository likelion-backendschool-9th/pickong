package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import java.util.UUID;

public interface PublicPlaceDetailUseCase {
    AdminPlaceDetail get(UUID placeId);
}
