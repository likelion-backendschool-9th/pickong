package com.pickong.collection.domain.model;

import com.pickong.common.domain.GeoPoint;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Only whitelisted public place data is accepted as a snapshot.
 *
 * @param imageUrl     구매 당시 대표 사진 주소 (places.image_url). 없으면 null
 * @param imageMediaId 그 사진의 미디어 행. DB가 이 행의 삭제를 막아 파일 정리에서 보호합니다. 외부 주소면 null
 */
public record CollectionVersionPlace(long placeId, UUID placePublicId, int position, String name, String address,
        GeoPoint location, String category, Details details, String imageUrl, Long imageMediaId) {

    public CollectionVersionPlace {
        if (!Double.isFinite(location.latitude()) || !Double.isFinite(location.longitude())) {
            throw new IllegalArgumentException("Snapshot coordinates must be finite");
        }
        if (details != null && details.phone() == null && details.description() == null
                && details.businessHours().isEmpty()) {
            details = null;
        }
        if (imageUrl != null && imageUrl.isBlank()) {
            imageUrl = null;
        }
        if (imageUrl == null) {
            imageMediaId = null;
        }
    }

    public record Details(String phone, String description, List<OpeningHours> businessHours) {
        public Details {
            businessHours = businessHours == null ? List.of() : businessHours.stream()
                    .sorted(Comparator.comparingInt(OpeningHours::dayOfWeek)).toList();
        }
    }

    public record OpeningHours(int dayOfWeek, int openTime, int closeTime, boolean closed) {}
}
