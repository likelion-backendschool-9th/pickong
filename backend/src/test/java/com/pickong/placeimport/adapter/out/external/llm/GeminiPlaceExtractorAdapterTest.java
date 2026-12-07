package com.pickong.placeimport.adapter.out.external.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.placeimport.application.dto.ExtractionOutcome;
import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.domain.vo.ExtractedCandidate;
import com.pickong.placeimport.domain.vo.ImportFailure;
import com.pickong.monitoring.application.port.in.PaidApiMeter;
import java.math.BigDecimal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Gemini 응답 해석 · 비용 계산 · 키 없음. 실제 API는 부르지 않습니다. */
class GeminiPlaceExtractorAdapterTest {

    private static final String RESPONSE = """
            {
              "candidates": [{
                "content": {"role": "model", "parts": [
                  {"text": "생각 요약", "thought": true},
                  {"text": "{\\"places\\": [{\\"name\\": \\"카페 온유\\", \\"address\\": \\"서울 성동구 연무장길 12\\", \\"region\\": \\"성수동\\", \\"evidence\\": \\"카페 온유에 갔다\\"}, {\\"name\\": \\" \\", \\"address\\": null, \\"region\\": null, \\"evidence\\": \\"\\"}, {\\"name\\": \\"모모\\", \\"address\\": null, \\"region\\": \\"성수동\\", \\"evidence\\": \\"소품샵 모모\\"}]}"}
                ]},
                "finishReason": "STOP"
              }],
              "usageMetadata": {"promptTokenCount": 1000, "candidatesTokenCount": 200, "thoughtsTokenCount": 50}
            }
            """;

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    @DisplayName("생각이 아닌 글자 부분의 JSON에서 장소를 읽고, 이름이 빈 항목은 버림. 출력 토큰은 생각 토큰 포함")
    void parse() {
        ExtractionOutcome outcome = adapter("key", "0.10", "0.40").parse(RESPONSE);

        assertThat(outcome.candidates()).containsExactly(
                new ExtractedCandidate("카페 온유", "서울 성동구 연무장길 12", "성수동", "카페 온유에 갔다"),
                new ExtractedCandidate("모모", null, "성수동", "소품샵 모모"));
        assertThat(outcome.inputTokens()).isEqualTo(1000);
        assertThat(outcome.outputTokens()).isEqualTo(250);
        // 1000 × 0.10 / 100만 + 250 × 0.40 / 100만
        assertThat(outcome.costUsd()).isEqualByComparingTo(new BigDecimal("0.000200"));
        assertThat(outcome.rawResponse()).startsWith("{\"places\"");
    }

    @Test
    @DisplayName("다 만들지 못한 응답(MAX_TOKENS · 차단)은 추출 실패(재시도 가능)")
    void unfinished() {
        String truncated = RESPONSE.replace("\"STOP\"", "\"MAX_TOKENS\"");
        assertThatThrownBy(() -> adapter("key", "0", "0").parse(truncated))
                .isInstanceOfSatisfying(ImportStepException.class,
                        e -> assertThat(e.failure()).isEqualTo(ImportFailure.EXTRACTION_FAILED));
        assertThatThrownBy(() -> adapter("key", "0", "0").parse("{\"promptFeedback\": {\"blockReason\": \"SAFETY\"}}"))
                .isInstanceOfSatisfying(ImportStepException.class,
                        e -> assertThat(e.failure()).isEqualTo(ImportFailure.EXTRACTION_FAILED));
    }

    @Test
    @DisplayName("HTTP 오류: 503 과부하 · 429 호출 한도는 붐빔, 그 밖의 5xx는 추출 실패, 4xx는 분석 불가")
    void httpFailures() {
        assertThat(GeminiPlaceExtractorAdapter.failureFor(503)).isEqualTo(ImportFailure.EXTRACTION_BUSY);
        assertThat(GeminiPlaceExtractorAdapter.failureFor(429)).isEqualTo(ImportFailure.EXTRACTION_BUSY);
        assertThat(GeminiPlaceExtractorAdapter.failureFor(500)).isEqualTo(ImportFailure.EXTRACTION_FAILED);
        assertThat(GeminiPlaceExtractorAdapter.failureFor(400)).isEqualTo(ImportFailure.EXTRACTION_UNAVAILABLE);
        assertThat(GeminiPlaceExtractorAdapter.failureFor(404)).isEqualTo(ImportFailure.EXTRACTION_UNAVAILABLE);
    }

    @Test
    @DisplayName("키가 없으면 부르지 않고 분석 불가(재시도 안 함)")
    void noKey() {
        assertThatThrownBy(() -> adapter("", "0", "0").extract("본문"))
                .isInstanceOfSatisfying(ImportStepException.class,
                        e -> assertThat(e.failure()).isEqualTo(ImportFailure.EXTRACTION_UNAVAILABLE));
    }

    @Test
    @DisplayName("실행 기록용 정보: 제공자 · 모델 · 프롬프트 버전")
    void info() {
        assertThat(adapter("key", "0", "0").info().promptVersion()).isEqualTo("v1");
        assertThat(adapter("key", "0", "0").info().model()).isEqualTo("gemini-3.5-flash-lite");
    }

    private GeminiPlaceExtractorAdapter adapter(String key, String inputPrice, String outputPrice) {
        return new GeminiPlaceExtractorAdapter(new GeminiProperties(key, null, null, null, null, null,
                new BigDecimal(inputPrice), new BigDecimal(outputPrice)), json, org.mockito.Mockito.mock(PaidApiMeter.class));
    }
}
