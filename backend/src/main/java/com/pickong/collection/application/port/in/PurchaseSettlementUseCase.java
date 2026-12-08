package com.pickong.collection.application.port.in;

import java.time.OffsetDateTime;
import java.util.List;

public interface PurchaseSettlementUseCase {
    List<Sale> lockEligibleSales(long sellerId, OffsetDateTime cutoff);

    List<Long> candidateSellers(OffsetDateTime cutoff, long after, int limit);

    void linkSettlement(long settlementId, List<Sale> sales);

    record Sale(long purchaseId, int amount, int fee) {
    }
}
