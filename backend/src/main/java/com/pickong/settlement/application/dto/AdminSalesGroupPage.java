package com.pickong.settlement.application.dto;

import com.pickong.collection.application.dto.SalesAmounts;
import com.pickong.collection.application.dto.SalesSlice;

public record AdminSalesGroupPage<T>(SalesSlice<T> page, SalesAmounts totals) {
}
