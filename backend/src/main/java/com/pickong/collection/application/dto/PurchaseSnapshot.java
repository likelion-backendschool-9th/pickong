package com.pickong.collection.application.dto;

import com.pickong.collection.domain.model.CollectionVersionPlace;
import java.time.OffsetDateTime;
import java.util.List;

public record PurchaseSnapshot(long purchaseId, long versionId, int versionNo, String title, String description,
        OffsetDateTime firstViewedAt, int placeCount, List<CollectionVersionPlace> places) {
}
