package com.pickong.place.application.dto;

import java.time.LocalDate;
import java.util.List;

public record AdminPlaceDetail(
        AdminPlaceSummary summary,
        String visibility,
        double lat,
        double lng,
        List<BusinessHours> businessHours,
        List<HoursException> hoursExceptions) {

    public AdminPlaceDetail {
        businessHours = List.copyOf(businessHours);
        hoursExceptions = List.copyOf(hoursExceptions);
    }

    public record BusinessHours(int dayOfWeek, int openTime, int closeTime, boolean closed) {
    }

    public record HoursException(LocalDate exceptionDate, boolean closed, Integer openTime, Integer closeTime, String note) {
    }
}
