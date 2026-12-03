package com.pickong.placeimport.domain.vo;

/**
 * LLM이 본문에서 뽑은 장소 하나. 본문에 없던 값은 null입니다.
 *
 * @param name     장소 이름 (필수)
 * @param address  정리한 주소 (예: 서울 성동구 연무장길 12). 본문에 없으면 null
 * @param region   동네 · 지역 이름 (예: 성수동). 본문에 없으면 null
 * @param evidence 장소를 언급한 본문 문장
 */
public record ExtractedCandidate(String name, String address, String region, String evidence) {

    public ExtractedCandidate {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("장소 이름이 없습니다.");
        }
        name = name.strip();
        address = blankToNull(address);
        region = blankToNull(region);
        evidence = blankToNull(evidence);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
