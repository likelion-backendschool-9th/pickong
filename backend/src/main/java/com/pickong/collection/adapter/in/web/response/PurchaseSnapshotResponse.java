package com.pickong.collection.adapter.in.web.response;

import com.pickong.collection.application.dto.PurchaseSnapshot;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import java.time.OffsetDateTime;
import java.util.List;

public record PurchaseSnapshotResponse(long purchaseId, long versionId, int versionNo, String title, String description,
        OffsetDateTime firstViewedAt, List<PlaceResponse> places) {
    public static PurchaseSnapshotResponse from(PurchaseSnapshot snapshot) {
        return new PurchaseSnapshotResponse(snapshot.purchaseId(), snapshot.versionId(), snapshot.versionNo(),
                snapshot.title(), snapshot.description(), snapshot.firstViewedAt(),
                snapshot.places().stream().map(PlaceResponse::from).toList());
    }

    public record PlaceResponse(int position, String name, String address, String category) {
        static PlaceResponse from(CollectionVersionPlace place) {
            return new PlaceResponse(place.position(), place.name(), place.address(), place.category());
        }
    }
}
