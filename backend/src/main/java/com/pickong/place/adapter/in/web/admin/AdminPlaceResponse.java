package com.pickong.place.adapter.in.web.admin;

import com.pickong.place.application.dto.AdminPlaceDetail;
import com.pickong.place.application.dto.AdminPlaceSummary;
import java.util.List;
import java.util.UUID;

public record AdminPlaceResponse(UUID id, String name, String address, String category, String sourceType, String imageUrl) {

    static AdminPlaceResponse from(AdminPlaceSummary place) {
        return new AdminPlaceResponse(place.id(), place.name(), place.address(), place.category(), place.sourceType(),
                place.imageUrl());
    }

    public record Detail(
            UUID id,
            String name,
            String address,
            String category,
            String sourceType,
            String imageUrl,
            String visibility,
            double lat,
            double lng,
            List<AdminPlaceDetail.BusinessHours> businessHours,
            List<AdminPlaceDetail.HoursException> hoursExceptions) {

        static Detail from(AdminPlaceDetail detail) {
            AdminPlaceSummary place = detail.summary();
            return new Detail(place.id(), place.name(), place.address(), place.category(), place.sourceType(),
                    place.imageUrl(), detail.visibility(), detail.lat(), detail.lng(), detail.businessHours(),
                    detail.hoursExceptions());
        }
    }
}
