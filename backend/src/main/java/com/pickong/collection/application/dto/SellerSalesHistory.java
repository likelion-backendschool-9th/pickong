package com.pickong.collection.application.dto;

import java.time.LocalDate;
import java.util.List;

public record SellerSalesHistory(List<Period> rows, SalesAmounts total) {
    public enum Unit { DAY, WEEK, MONTH }

    public record Period(LocalDate from, LocalDate to, SalesAmounts amounts) {}
}
