package com.pickong.placeimport.application.dto;

import java.util.List;

/**
 * 장소 후보 하나. 작업 결과(import_jobs.result)에 저장하는 값입니다. 이미 저장한 장소인지는 회원마다 달라 읽을 때 계산합니다.
 *
 * @param tempId           작업 안에서만 쓰는 후보 id (c1, c2 …)
 * @param extractedName    본문에서 뽑은 장소 이름
 * @param extractedAddress 본문에서 뽑아 정리한 주소. 없으면 동네 이름, 그것도 없으면 null
 * @param evidence         장소를 언급한 본문 문장. 없으면 null
 * @param matchedPlace     확인된 장소. 확인이 필요하면 null
 * @param alternatives     고를 수 있는 다른 장소 (일치도 순). 확인이 필요하면 가장 비슷한 장소가 맨 앞
 * @param confidence       가장 비슷한 장소의 일치도 (0~1)
 * @param needsReview      자동으로 고르지 않고 사용자 확인이 필요한지
 * @param duplicateOf      같은 글에서 먼저 나온 같은 장소 후보의 tempId. 아니면 null
 * @param geocodedLocation 확인이 필요하고 주소가 있는 후보의 주소를 좌표로 바꾼 위치. 못 바꿨으면 null
 */
public record ImportCandidate(
        String tempId,
        String extractedName,
        String extractedAddress,
        String evidence,
        ImportPlace matchedPlace,
        List<ImportPlace> alternatives,
        double confidence,
        boolean needsReview,
        String duplicateOf,
        GeocodedLocation geocodedLocation) {

    public ImportCandidate {
        alternatives = alternatives == null ? List.of() : List.copyOf(alternatives);
    }
}
