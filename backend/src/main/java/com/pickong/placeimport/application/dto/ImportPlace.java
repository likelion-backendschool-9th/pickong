package com.pickong.placeimport.application.dto;

import com.pickong.place.application.dto.PlaceSearchItem;

/**
 * 후보와 맞춘 장소. 작업이 끝날 때의 값을 결과(import_jobs.result)에 그대로 저장합니다.
 *
 * @param id 장소 공개 id
 */
public record ImportPlace(
        String id,
        String name,
        String address,
        String region,
        double latitude,
        double longitude,
        String category,
        String sourceType,
        String visibility,
        String description,
        String imageUrl) {

    public static ImportPlace from(PlaceSearchItem item) {
        return new ImportPlace(item.publicId().toString(), item.name(), item.address(), item.region(),
                item.latitude(), item.longitude(), item.category(), item.sourceType(), item.visibility(),
                item.description(), item.imageUrl());
    }
}
