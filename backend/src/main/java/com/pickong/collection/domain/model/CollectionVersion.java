package com.pickong.collection.domain.model;

import com.pickong.collection.domain.vo.PinColor;
import java.time.OffsetDateTime;
import java.util.List;

/** A purchase-time copy of a collection. Its place count is derived from its immutable children. */
public record CollectionVersion(Long id, long collectionId, int versionNo, String title, String description,
        PinColor pinColor, String pinIcon, short fingerprintVersion, byte[] contentFingerprint,
        OffsetDateTime createdAt, List<CollectionVersionPlace> places) {

    public CollectionVersion {
        contentFingerprint = contentFingerprint.clone();
        places = List.copyOf(places);
    }

    @Override
    public byte[] contentFingerprint() {
        return contentFingerprint.clone();
    }

    public int placeCount() {
        return places.size();
    }
}
