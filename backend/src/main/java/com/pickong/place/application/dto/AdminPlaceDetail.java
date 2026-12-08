package com.pickong.place.application.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * 장소 상세. 관리자 상세와 회원 상세(#312)가 함께 씁니다.
 *
 * @param description 장소 설명. 없으면 null
 * @param ownerId 만든 회원의 내부 id(CUSTOM 장소). SYSTEM 장소면 null. 회원 상세가 내 장소인지(isOwner) 판단할 때 씁니다(#505)
 */
public record AdminPlaceDetail(
        AdminPlaceSummary summary,
        String visibility,
        double lat,
        double lng,
        List<BusinessHours> businessHours,
        List<HoursException> hoursExceptions,
        String description,
        Long ownerId) {

    public AdminPlaceDetail {
        businessHours = List.copyOf(businessHours);
        hoursExceptions = List.copyOf(hoursExceptions);
    }

    public record BusinessHours(int dayOfWeek, int openTime, int closeTime, boolean closed) {
    }

    public record HoursException(LocalDate exceptionDate, boolean closed, Integer openTime, Integer closeTime, String note) {
    }
}
