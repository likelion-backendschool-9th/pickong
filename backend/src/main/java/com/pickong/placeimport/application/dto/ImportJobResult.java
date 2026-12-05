package com.pickong.placeimport.application.dto;

import java.util.List;

/**
 * 가져오기 작업 상태와 결과.
 *
 * @param id            작업 id. 본인만 쓰는 값이라 내부 id입니다
 * @param sourceType    URL · TEXT
 * @param sourceValue   받은 링크 또는 텍스트 원문
 * @param status        RUNNING · DONE · FAILED · CANCELED
 * @param step          지금 단계 (0~4)
 * @param totalSteps    전체 단계 수 (4)
 * @param failureCode   실패 사유 코드 (ImportFailure). FAILED일 때만
 * @param failureReason 화면에 보여 줄 실패 문장. FAILED일 때만
 * @param candidates    후보 목록. DONE일 때만, 아니면 빈 목록
 */
public record ImportJobResult(
        long id,
        String sourceType,
        String sourceValue,
        String status,
        int step,
        int totalSteps,
        String failureCode,
        String failureReason,
        List<ImportCandidateResult> candidates) {
}
