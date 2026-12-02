package com.pickong.placeimport.application.dto;

/**
 * 추출에 쓰는 LLM. 실행 기록에서 제공자 · 모델 · 프롬프트 버전별 결과를 비교하는 데 씁니다.
 *
 * @param provider      제공자 (예: GEMINI)
 * @param model         모델 이름 (예: gemini-3.5-flash-lite)
 * @param promptVersion 프롬프트 파일 이름 (resources/prompts/place-import/{버전}.md)
 */
public record ExtractorInfo(String provider, String model, String promptVersion) {
}
