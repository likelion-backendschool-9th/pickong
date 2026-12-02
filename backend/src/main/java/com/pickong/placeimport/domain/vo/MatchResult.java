package com.pickong.placeimport.domain.vo;

import java.util.List;

/**
 * 후보 하나를 장소와 맞춘 결과 (CandidateMatchPolicy).
 *
 * @param matchedId      확인된 장소 id. 확인이 필요하면 null
 * @param alternativeIds 사용자가 고를 수 있는 다른 장소 id (일치도 순). 확인이 필요하면 가장 비슷한 장소가 맨 앞
 * @param confidence     가장 비슷한 장소의 일치도 (0~1). 맞는 장소가 없으면 0
 * @param needsReview    자동으로 고르지 않고 사용자 확인이 필요한지
 */
public record MatchResult(String matchedId, List<String> alternativeIds, double confidence, boolean needsReview) {

    public MatchResult {
        alternativeIds = List.copyOf(alternativeIds);
        if (needsReview == (matchedId != null)) {
            throw new IllegalArgumentException("확인된 장소가 있으면 확인이 필요하지 않습니다.");
        }
    }
}
