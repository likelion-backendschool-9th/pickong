package com.pickong.collection.adapter.in.web.response;

import com.pickong.collection.application.dto.CollectionVersionSummary;
import java.time.OffsetDateTime;

/** 판매 버전 목록의 한 줄 (GET /collections/{collectionId}/versions). */
public record CollectionVersionResponse(int versionNo, String title, String description, int placeCount,
        OffsetDateTime createdAt) {

    public static CollectionVersionResponse from(CollectionVersionSummary version) {
        return new CollectionVersionResponse(version.versionNo(), version.title(), version.description(),
                version.placeCount(), version.createdAt());
    }
}
