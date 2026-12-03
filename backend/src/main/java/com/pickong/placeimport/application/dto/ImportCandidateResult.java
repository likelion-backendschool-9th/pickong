package com.pickong.placeimport.application.dto;

/**
 * 화면에 보여 줄 후보.
 *
 * @param alreadySaved 확인된 장소가 이미 내 지도에 있는지 (읽을 때 계산)
 */
public record ImportCandidateResult(ImportCandidate candidate, boolean alreadySaved) {
}
