package com.pickong.placeimport.adapter.in.web.response;

import com.pickong.placeimport.application.dto.ImportCandidate;
import com.pickong.placeimport.application.dto.ImportCandidateResult;
import com.pickong.placeimport.application.dto.ImportJobResult;
import com.pickong.placeimport.application.dto.ImportPlace;
import java.util.List;

/**
 * 가져오기 작업. 프론트 ImportJobDto와 같은 필드입니다 (common_blueprint 5.17).
 *
 * @param id            작업 id. 본인만 쓰는 값이라 내부 id를 문자열로 보냅니다
 * @param status        RUNNING · DONE · FAILED · CANCELED
 * @param failureCode   실패 사유 코드. FAILED일 때만
 * @param failureReason 화면에 그대로 보여 줄 실패 문장. FAILED일 때만
 * @param candidates    DONE일 때만, 아니면 빈 목록
 */
public record ImportJobResponse(
        String id,
        SourceResponse source,
        String status,
        int step,
        int totalSteps,
        String failureCode,
        String failureReason,
        List<CandidateResponse> candidates) {

    /** 텍스트 입력은 매번 polling할 때 원문 전체를 다시 보내지 않도록 앞부분만 보냅니다. */
    static final int TEXT_PREVIEW_LENGTH = 100;

    public static ImportJobResponse from(ImportJobResult result) {
        return new ImportJobResponse(
                String.valueOf(result.id()),
                new SourceResponse(result.sourceType(), sourceValue(result)),
                result.status(),
                result.step(),
                result.totalSteps(),
                result.failureCode(),
                result.failureReason(),
                result.candidates().stream().map(CandidateResponse::from).toList());
    }

    private static String sourceValue(ImportJobResult result) {
        String value = result.sourceValue();
        if (!"TEXT".equals(result.sourceType()) || value.length() <= TEXT_PREVIEW_LENGTH) {
            return value;
        }
        int end = TEXT_PREVIEW_LENGTH;
        if (Character.isHighSurrogate(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }

    /**
     * @param type  URL · TEXT
     * @param value 링크, 또는 텍스트의 앞 100자
     */
    public record SourceResponse(String type, String value) {
    }

    /**
     * 장소 후보.
     *
     * @param extractedAddress 본문에서 뽑아 정리한 주소. 없으면 동네 이름, 그것도 없으면 null
     * @param evidence         장소를 언급한 본문 문장. 없으면 null
     * @param matchedPlace     확인된 장소. 확인이 필요하면 null
     * @param alternatives     고를 수 있는 다른 장소 (일치도 순)
     * @param confidence       가장 비슷한 장소의 일치도 (0~1)
     * @param needsReview      자동으로 고르지 않는 후보 (확인 필요)
     * @param duplicateOf      같은 글에서 먼저 나온 같은 장소 후보의 tempId
     * @param alreadySaved     확인된 장소가 이미 내 지도에 있음
     * @param geocodedLocation 우리 DB에 없는 장소의 주소를 좌표로 바꾼 위치(건물 기준). 못 바꿨으면 null
     */
    public record CandidateResponse(
            String tempId,
            String extractedName,
            String extractedAddress,
            String evidence,
            PlaceResponse matchedPlace,
            List<PlaceResponse> alternatives,
            double confidence,
            boolean needsReview,
            String duplicateOf,
            boolean alreadySaved,
            LocationResponse geocodedLocation) {

        static CandidateResponse from(ImportCandidateResult result) {
            ImportCandidate c = result.candidate();
            return new CandidateResponse(
                    c.tempId(),
                    c.extractedName(),
                    c.extractedAddress(),
                    c.evidence(),
                    c.matchedPlace() == null ? null : PlaceResponse.from(c.matchedPlace()),
                    c.alternatives().stream().map(PlaceResponse::from).toList(),
                    c.confidence(),
                    c.needsReview(),
                    c.duplicateOf(),
                    result.alreadySaved(),
                    c.geocodedLocation() == null ? null : new LocationResponse(
                            c.geocodedLocation().latitude(), c.geocodedLocation().longitude(), c.geocodedLocation().roadAddress()));
        }
    }

    /**
     * 주소를 좌표로 바꾼 위치 (WGS84).
     *
     * @param roadAddress 찾은 건물의 도로명주소
     */
    public record LocationResponse(double lat, double lng, String roadAddress) {
    }

    /**
     * 장소. 프론트 PlaceDto와 같은 필드입니다 (저장 장소 응답의 place와 같음).
     *
     * @param id            장소 공개 id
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

        static PlaceResponse from(ImportPlace place) {
            return new PlaceResponse(
                    place.id(),
                    place.name(),
                    place.address(),
                    place.region(),
                    place.latitude(),
                    place.longitude(),
                    place.category(),
                    "CUSTOM".equals(place.sourceType()),
                    place.visibility(),
                    place.description(),
                    place.imageUrl(),
                    null);
        }
    }
}
