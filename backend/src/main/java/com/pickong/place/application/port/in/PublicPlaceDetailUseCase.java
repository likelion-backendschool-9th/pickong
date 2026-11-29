package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import java.util.UUID;

public interface PublicPlaceDetailUseCase {
    Detail get(long viewerId, UUID placeId);

    record Detail(AdminPlaceDetail place, boolean saved) { }
}
