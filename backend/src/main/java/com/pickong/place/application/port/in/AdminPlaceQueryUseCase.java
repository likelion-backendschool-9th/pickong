package com.pickong.place.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceSummary;
import java.util.List;
import java.util.UUID;

public interface AdminPlaceQueryUseCase {
    List<AdminPlaceSummary> list();

    AdminPlaceDetail get(UUID placeId);
}
