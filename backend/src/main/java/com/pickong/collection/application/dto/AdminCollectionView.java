package com.pickong.collection.application.dto;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminCollectionView(UUID id, String title, String owner, String visibility, Integer price,
        boolean saleEnabled, boolean saleBlocked, boolean hidden, int placeCount, long purchaseCount,
        long salesCount, BigDecimal ratingAverage, int ratingCount, OffsetDateTime createdAt) {
    public enum Filter { ALL, PAID, FREE, HIDDEN, SALE_STOPPED }

    public enum Action { HIDE, RESTORE, BLOCK_SALE, UNBLOCK_SALE }

    public record Page(List<AdminCollectionView> items, boolean hasMore) {}

    public record Detail(AdminCollectionView collection, String description, List<Place> places,
            List<Report> reports, long pendingRefundCount, Long netSales) {}

    public record Place(UUID id, String name) {}

    public record Report(String id, String reason, String status, OffsetDateTime createdAt) {}
}
