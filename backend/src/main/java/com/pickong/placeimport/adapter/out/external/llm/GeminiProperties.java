package com.pickong.placeimport.adapter.out.external.llm;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Gemini API 설정 (pickong.place-import.gemini.*). 키는 환경변수 GEMINI_API_KEY로만 넣습니다.
 * 키가 없어도 앱은 시작하고, 가져오기만 EXTRACTION_UNAVAILABLE로 실패합니다.
 *
 * @param apiKey                Google AI Studio에서 발급한 키
 * @param model                 모델 이름 (기본 gemini-3.5-flash-lite)
 * @param baseUrl               API 주소 (기본 https://generativelanguage.googleapis.com)
 * @param timeout               응답 시간 제한 (기본 60초)
 * @param thinkingLevel         생각 정도 minimal · low · medium · high (기본 low)
 * @param maxOutputTokens       최대 출력 토큰 (기본 8192)
 * @param inputPricePerMillion  입력 100만 토큰당 달러. 무료 플랜은 0 (기본 0)
 * @param outputPricePerMillion 출력 100만 토큰당 달러 (생각 토큰 포함). 무료 플랜은 0 (기본 0)
 */
@ConfigurationProperties("pickong.place-import.gemini")
public record GeminiProperties(
        String apiKey,
        String model,
        String baseUrl,
        Duration timeout,
        String thinkingLevel,
        Integer maxOutputTokens,
        BigDecimal inputPricePerMillion,
        BigDecimal outputPricePerMillion) {

    public GeminiProperties {
        apiKey = apiKey == null ? "" : apiKey.strip();
        model = model == null || model.isBlank() ? "gemini-3.5-flash-lite" : model.strip();
        baseUrl = baseUrl == null || baseUrl.isBlank() ? "https://generativelanguage.googleapis.com" : baseUrl.strip();
        timeout = timeout == null ? Duration.ofSeconds(60) : timeout;
        thinkingLevel = thinkingLevel == null || thinkingLevel.isBlank() ? "low" : thinkingLevel.strip();
        maxOutputTokens = maxOutputTokens == null || maxOutputTokens <= 0 ? 8192 : maxOutputTokens;
        inputPricePerMillion = inputPricePerMillion == null ? BigDecimal.ZERO : inputPricePerMillion;
        outputPricePerMillion = outputPricePerMillion == null ? BigDecimal.ZERO : outputPricePerMillion;
    }

    public boolean hasApiKey() {
        return !apiKey.isEmpty();
    }
}
