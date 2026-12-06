package com.pickong.collection.domain.model;

import com.pickong.common.domain.GeoPoint;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Only whitelisted public place data is accepted as a snapshot. */
public record CollectionVersionPlace(long placeId, UUID placePublicId, int position, String name, String address,
        GeoPoint location, String category, Details details) {

    public CollectionVersionPlace {
        if (!Double.isFinite(location.latitude()) || !Double.isFinite(location.longitude())) {
            throw new IllegalArgumentException("Snapshot coordinates must be finite");
        }
        if (details != null && details.phone() == null && details.description() == null
                && details.businessHours().isEmpty()) {
            details = null;
        }
    }

    public record Details(String phone, String description, List<OpeningHours> businessHours) {
        public Details {
            businessHours = businessHours == null ? List.of() : businessHours.stream()
                    .sorted(Comparator.comparingInt(OpeningHours::dayOfWeek)).toList();
        }
    }

    public record OpeningHours(int dayOfWeek, int openTime, int closeTime, boolean closed) {}
}
