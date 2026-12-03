package com.pickong.placeimport.domain.vo;

/**
 * 후보와 맞춰 볼 우리 DB 장소 (CandidateMatchPolicy 입력). place 모듈의 값을 이 모듈 값으로 옮긴 것입니다.
 *
 * @param id 장소 공개 id
 */
public record PlaceOption(String id, String name, String address, String region) {
}
