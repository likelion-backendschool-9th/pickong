package com.pickong.place.application.port.out;

import com.pickong.common.domain.GeoPoint;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface AdminPlaceMutationPort {

    /** Holds the active public place row lock until the surrounding write transaction ends. */
    Optional<LockedPlace> lockActivePublic(UUID placeId);

    void update(long placeId, EditableFields fields, boolean locationChanged, OffsetDateTime now);

    void softDelete(long placeId, OffsetDateTime now);

    record LockedPlace(long id, String sourceType, EditableFields fields) {
    }

    record EditableFields(String name, String address, String category, GeoPoint location, Long imageMediaId, String imageUrl) {
    }
}
