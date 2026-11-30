package com.pickong.savedplace.application.port.in;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.util.UUID;

public interface MemberPlaceDetailUseCase {
    Detail get(long memberId, UUID placeId);

    record Detail(AdminPlaceDetail place, SavedPlaceResult saved) { }
}
