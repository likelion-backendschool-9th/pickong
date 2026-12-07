package com.pickong.collection.adapter.in.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pickong.collection.application.dto.PurchaseSnapshot;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import java.time.OffsetDateTime;
import java.util.List;

public record PurchaseSnapshotResponse(long purchaseId, long versionId, int versionNo, String title, String description,
        @JsonInclude(JsonInclude.Include.ALWAYS) OffsetDateTime firstViewedAt, int placeCount,
        @JsonInclude(JsonInclude.Include.NON_NULL) List<PlaceResponse> places) {
    public static PurchaseSnapshotResponse from(PurchaseSnapshot snapshot) {
        return new PurchaseSnapshotResponse(snapshot.purchaseId(), snapshot.versionId(), snapshot.versionNo(),
                snapshot.title(), snapshot.description(), snapshot.firstViewedAt(), snapshot.placeCount(),
                snapshot.firstViewedAt() == null ? null : snapshot.places().stream().map(PlaceResponse::from).toList());
    }

    /** @param imageUrl 구매 당시 대표 사진. 없으면 null (사진 보존 전에 만든 버전도 null) */
    public record PlaceResponse(int position, String name, String address, String category,
            @JsonInclude(JsonInclude.Include.ALWAYS) String imageUrl) {
        static PlaceResponse from(CollectionVersionPlace place) {
            return new PlaceResponse(place.position(), place.name(), place.address(), place.category(),
                    place.imageUrl());
        }
    }
}
