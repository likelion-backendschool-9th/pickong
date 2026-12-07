package com.pickong.settlement.application.dto;

import com.pickong.collection.application.dto.CollectionSalesRow;
import com.pickong.collection.application.dto.DailySales;
import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesIssue;
import com.pickong.collection.application.dto.SellerSalesRow;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public record AdminSalesReport(LocalDate from, LocalDate to, OffsetDateTime generatedAt, SalesAmounts summary,
        SalesAmounts previous, List<DailySales> daily, List<CollectionSalesRow> collections, List<SellerSalesRow> sellers,
        List<SalesIssue> issues) {
}
