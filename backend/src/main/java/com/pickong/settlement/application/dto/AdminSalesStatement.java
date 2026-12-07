package com.pickong.settlement.application.dto;

import com.pickong.collection.application.dto.SalesAmounts;
import java.time.OffsetDateTime;
import java.util.List;

public record AdminSalesStatement(int year, OffsetDateTime generatedAt, List<Month> months, SalesAmounts total) {
    public record Month(String month, boolean closed, SalesAmounts amounts) {
    }
}
