package com.pickong.place.application.dto;

import java.time.LocalDate;
import java.util.List;

public record CreateAdminPlaceCommand(String name, String address, String category, Double lat, Double lng,
        List<WeeklyHours> businessHours, List<ExceptionHours> hoursExceptions, Long mediaId) {

    public record WeeklyHours(Integer dayOfWeek, Integer openTime, Integer closeTime, Boolean closed) {
    }

    public record ExceptionHours(LocalDate exceptionDate, Boolean closed, Integer openTime, Integer closeTime, String note) {
    }
}
