/**
 * LLM 장소 후보 추출 (PlaceCandidateExtractorPort 구현). 지금은 Gemini API(GeminiPlaceExtractorAdapter)입니다.
 * 프롬프트는 resources/prompts/place-import/에 버전별 파일로 두고, 사용한 버전 · 토큰 · 비용을 결과에 담습니다.
 */
package com.pickong.placeimport.adapter.out.external.llm;
