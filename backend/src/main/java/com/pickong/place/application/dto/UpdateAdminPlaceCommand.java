package com.pickong.place.application.dto;

import com.pickong.place.application.dto.CreateAdminPlaceCommand.ExceptionHours;
import com.pickong.place.application.dto.CreateAdminPlaceCommand.WeeklyHours;
import java.util.List;

/** Null fields are omitted, except when mediaSpecified is true: then a null mediaId removes the photo. */
public record UpdateAdminPlaceCommand(String name, String address, String category, Double lat, Double lng,
        List<WeeklyHours> businessHours, List<ExceptionHours> hoursExceptions, boolean mediaSpecified, Long mediaId) {

    public boolean isEmpty() {
        return name == null && address == null && category == null && lat == null && lng == null
                && businessHours == null && hoursExceptions == null && !mediaSpecified;
    }
}
