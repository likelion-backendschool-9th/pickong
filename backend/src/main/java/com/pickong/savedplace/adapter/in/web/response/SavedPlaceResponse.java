package com.pickong.savedplace.adapter.in.web.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.pickong.savedplace.adapter.in.web.SourceTypes;
import com.pickong.savedplace.application.dto.SavedPlaceInfo;
import com.pickong.savedplace.application.dto.SavedPlaceResult;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * 내 저장 장소. 프론트 SavedPlaceDto와 같은 필드입니다.
 *
 * @param id 저장 장소 id. 본인만 쓰는 값이라 내부 id를 문자열로 보냅니다.
 * @param collectionIds 이 장소를 담은 내 컬렉션의 공개 id (#571). 내 컬렉션 목록과 같은 기준 · 순서이고, 없으면 빈 목록입니다.
 * @param photo 내가 올린 사진 (#292). 없으면 null. 장소 기본 사진(place.imageUrl)과 별개이고, 화면은 내 사진을 먼저 보여 줍니다.
 *              지금은 장소당 1장입니다 (여러 장으로 늘리면 photos 목록으로 바꿈)
 * @param copiedFromPlaceId 남의 내 장소를 가져와 만든 복제본이면 원본 장소의 공개 id, 아니면 null (#509).
 *              화면은 원래 게시물의 장소(원본 id)도 "저장됨"으로 보여 줄 때 씁니다
 * @param canSubmitPlace 공개 지도에 제보할 수 있는지. 목록과 장소 상세(#524)에만 있고 수정 응답에서는 생략합니다
 * @param submissionStatus 이 장소를 원본으로 한 가장 최근 제보의 상태(PENDING · APPROVED · REJECTED).
 *              목록과 장소 상세(#524)에만 있고, 제보한 적이 없거나 수정 응답이면 생략합니다 (#519)
 * @param submissionRejectReason 가장 최근 제보가 반려면 관리자가 남긴 사유. 아니면 생략합니다 (#519)
 */
public record SavedPlaceResponse(
        String id,
        PlaceResponse place,
        List<String> collectionIds,
        String visitStatus,
        String memo,
        OffsetDateTime savedAt,
        SourceResponse source,
        SavedPlacePhotoResponse photo,
        String copiedFromPlaceId,
        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean canSubmitPlace,
        @JsonInclude(JsonInclude.Include.NON_NULL) String submissionStatus,
        @JsonInclude(JsonInclude.Include.NON_NULL) String submissionRejectReason) {

    public static SavedPlaceResponse from(SavedPlaceResult result) {
        return from(result, null, null, null);
    }

    public static SavedPlaceResponse from(SavedPlaceResult result, Boolean canSubmitPlace, String submissionStatus,
                                          String submissionRejectReason) {
        return new SavedPlaceResponse(
                String.valueOf(result.id()),
                PlaceResponse.from(result.place()),
                result.collectionIds(),
                result.visitStatus(),
                result.memo(),
                result.savedAt(),
                SourceResponse.from(result.source(), result.sourceRefId(), result.sourceLabel()),
                result.photo() == null ? null : SavedPlacePhotoResponse.from(result.photo()),
                result.place().copiedFromPublicId() == null ? null : result.place().copiedFromPublicId().toString(),
                canSubmitPlace,
                submissionStatus,
                submissionRejectReason);
    }

    /**
     * 장소. 프론트 PlaceDto와 같은 필드입니다.
     *
     * @param id 장소 공개 id
     * @param businessHours 영업시간을 아직 수집하지 않아 항상 null입니다.
     */
    public record PlaceResponse(
            String id,
            String name,
            String address,
            String region,
            double lat,
            double lng,
            String category,
            boolean isCustom,
            String visibility,
            String description,
            String imageUrl,
            Object businessHours) {

        private static final String CUSTOM = "CUSTOM";

        private static PlaceResponse from(SavedPlaceInfo place) {
            return new PlaceResponse(
                    place.publicId().toString(),
                    place.name(),
                    place.address(),
                    place.region(),
                    place.latitude(),
                    place.longitude(),
                    place.category(),
                    CUSTOM.equals(place.sourceType()),
                    place.visibility(),
                    place.description(),
                    place.imageUrl(),
                    null);
        }
    }

    /**
     * 저장 출처. type은 프론트 SavedPlaceSourceType 값입니다 (SourceTypes).
     *
     * @param refId 게시물 출처면 게시물 공개 id, 링크 가져오기면 원문 URL. 없으면 null
     * @param label 저장할 때 받은 문구. 없으면 종류별 기본 문구
     */
    public record SourceResponse(String type, String refId, String label) {

        private static SourceResponse from(String source, String refId, String label) {
            String type = SourceTypes.toApi(source);
            return new SourceResponse(type, refId, label == null ? SourceTypes.defaultLabel(type) : label);
        }
    }
}
