package com.pickong.placeimport.application.dto;

import com.pickong.placeimport.domain.vo.ExtractedCandidate;
import java.math.BigDecimal;
import java.util.List;

/**
 * LLM 추출 한 번의 결과.
 *
 * @param candidates   본문에 나온 순서대로의 장소 후보
 * @param inputTokens  입력 토큰 수. 제공자가 알려 주지 않으면 null
 * @param outputTokens 출력 토큰 수(생각 토큰 포함). 제공자가 알려 주지 않으면 null
 * @param costUsd      설정한 단가로 계산한 예상 비용
 * @param rawResponse  모델이 돌려준 JSON 원문 (실행 기록용)
 */
public record ExtractionOutcome(
        List<ExtractedCandidate> candidates,
        Integer inputTokens,
        Integer outputTokens,
        BigDecimal costUsd,
        String rawResponse) {

    public ExtractionOutcome {
        candidates = List.copyOf(candidates);
    }
}
