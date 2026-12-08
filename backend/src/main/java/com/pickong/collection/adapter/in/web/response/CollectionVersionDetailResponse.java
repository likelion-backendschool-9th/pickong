package com.pickong.collection.adapter.in.web.response;

import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 판매 버전 상세 (GET /collections/{collectionId}/versions/{versionNo}). 구매 당시 내용이라 원본 장소가 바뀌거나 지워져도 그대로입니다.
 * 내부 id(버전 · 장소 행)와 내용 지문은 내보내지 않습니다.
 */
public record CollectionVersionDetailResponse(int versionNo, String title, String description, String pinColor,
        String pinIcon, int placeCount, OffsetDateTime createdAt, List<PlaceResponse> places) {

    /**
     * @param placeId     원본 장소의 공개 id (원본이 지워졌을 수 있음)
     * @param description 장소 설명. 직접 추가한 장소는 상세를 복사하지 않아 null
     * @param businessHours 요일(0~6) 순. 시각은 자정부터의 분, 1440을 넘는 종료는 다음 날
     * @param imageUrl    구매 당시 대표 사진. 없으면 null (사진 보존 전에 만든 버전도 null)
     */
    public record PlaceResponse(int position, UUID placeId, String name, String address, double lat, double lng,
            String category, String phone, String description, List<BusinessHoursResponse> businessHours,
            String imageUrl) {

        static PlaceResponse from(CollectionVersionPlace place) {
            var details = place.details();
            return new PlaceResponse(place.position(), place.placePublicId(), place.name(), place.address(),
                    place.location().latitude(), place.location().longitude(), place.category(),
                    details == null ? null : details.phone(),
                    details == null ? null : details.description(),
                    details == null ? List.of() : details.businessHours().stream()
                            .map(BusinessHoursResponse::from).toList(),
                    place.imageUrl());
        }
    }

    public record BusinessHoursResponse(int dayOfWeek, int openTime, int closeTime, boolean closed) {
        static BusinessHoursResponse from(CollectionVersionPlace.OpeningHours hours) {
            return new BusinessHoursResponse(hours.dayOfWeek(), hours.openTime(), hours.closeTime(), hours.closed());
        }
    }

    public static CollectionVersionDetailResponse from(CollectionVersion version) {
        return new CollectionVersionDetailResponse(version.versionNo(), version.title(), version.description(),
                version.pinColor().name(), version.pinIcon(), version.placeCount(), version.createdAt(),
                version.places().stream().map(PlaceResponse::from).toList());
    }
}
