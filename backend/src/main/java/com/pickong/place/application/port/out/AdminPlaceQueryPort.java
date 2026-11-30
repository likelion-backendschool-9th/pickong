package com.pickong.place.application.port.out;

import com.pickong.place.application.dto.AdminPlaceSummary;
import java.util.List;

public interface AdminPlaceQueryPort extends PublicPlaceDetailQueryPort {
    List<AdminPlaceSummary> findActivePublicPlaces();

    /** Includes soft-deleted places, which still own their photo reference. */
    boolean isImageInUse(long mediaId);

    boolean isImageInUseByAnotherPlace(long mediaId, long placeId);
}
