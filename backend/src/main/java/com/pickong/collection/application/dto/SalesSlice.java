package com.pickong.collection.application.dto;

import java.util.List;

public record SalesSlice<T>(List<T> items, long total) {
}
