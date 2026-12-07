package com.pickong.collection.application.dto;

import java.time.LocalDate;

public record DailySales(LocalDate date, SalesAmounts amounts) {
}
