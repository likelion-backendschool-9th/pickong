package com.pickong.placeimport.application.port.out;

import com.pickong.placeimport.application.dto.ExtractionOutcome;
import com.pickong.placeimport.application.dto.ExtractorInfo;

/** 본문에서 장소 이름 · 주소 · 동네를 뽑는 LLM. 제공자 · 모델 · 프롬프트를 바꿀 때 구현만 바꿉니다. */
public interface PlaceCandidateExtractorPort {

    /**
     * @param content 정리한 본문 (ContentNormalizer)
     * @throws ImportStepException 키 없음 · 호출 실패 · 응답 형식 오류
     */
    ExtractionOutcome extract(String content);

    /** 실행 기록에 남길 제공자 · 모델 · 프롬프트 버전 */
    ExtractorInfo info();
}
