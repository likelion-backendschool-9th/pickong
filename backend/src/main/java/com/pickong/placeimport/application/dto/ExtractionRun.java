package com.pickong.placeimport.application.dto;

import java.math.BigDecimal;

/**
 * LLM 호출 한 번의 기록 (import_extraction_runs). 실패한 호출도 남깁니다.
 *
 * @param succeeded  성공했는지
 * @param errorCode  실패 사유 코드. 성공이면 null
 * @param outcome    성공했을 때의 결과. 실패면 null
 * @param durationMs 호출에 걸린 시간
 */
public record ExtractionRun(
        long jobId,
        ExtractorInfo extractor,
        boolean succeeded,
        String errorCode,
        ExtractionOutcome outcome,
        long durationMs) {

    public Integer candidateCount() {
        return outcome == null ? null : outcome.candidates().size();
    }

    public Integer inputTokens() {
        return outcome == null ? null : outcome.inputTokens();
    }

    public Integer outputTokens() {
        return outcome == null ? null : outcome.outputTokens();
    }

    public BigDecimal costUsd() {
        return outcome == null ? null : outcome.costUsd();
    }

    public String rawResponse() {
        return outcome == null ? null : outcome.rawResponse();
    }
}
