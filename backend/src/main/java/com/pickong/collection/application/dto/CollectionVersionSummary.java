package com.pickong.collection.application.dto;

import java.time.OffsetDateTime;

/** 판매 버전 목록의 한 줄. 장소는 담지 않습니다 (상세는 CollectionVersion). */
public record CollectionVersionSummary(int versionNo, String title, String description, int placeCount,
        OffsetDateTime createdAt) {
}
