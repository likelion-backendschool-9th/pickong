package com.pickong.placeimport.adapter.out.external.llm;

import com.pickong.monitoring.application.port.in.PaidApiMeter;
import com.pickong.placeimport.application.dto.ExtractionOutcome;
import com.pickong.placeimport.application.dto.ExtractorInfo;
import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.placeimport.application.port.out.PlaceCandidateExtractorPort;
import com.pickong.placeimport.domain.vo.ExtractedCandidate;
import com.pickong.placeimport.domain.vo.ImportFailure;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gemini API(generateContent)로 장소를 뽑습니다. 응답은 JSON 스키마 형식(responseJsonSchema)으로 받아 그대로 읽습니다.
 * <ul>
 *   <li>프롬프트: resources/prompts/place-import/{@value #PROMPT_VERSION}.md (바꿀 때는 새 버전 파일을 추가)</li>
 *   <li>503 과부하 · 429 호출 한도 → EXTRACTION_BUSY (기다렸다가 여러 번 재시도)</li>
 *   <li>그 밖의 5xx · 시간 초과 · 응답 형식 오류 → EXTRACTION_FAILED (한 번 재시도)</li>
 *   <li>키 없음 · 그 밖의 4xx(키 거절, 모델 이름 오류) → EXTRACTION_UNAVAILABLE (재시도 안 함)</li>
 * </ul>
 */
@Component
@EnableConfigurationProperties(GeminiProperties.class)
public class GeminiPlaceExtractorAdapter implements PlaceCandidateExtractorPort {

    private static final Logger log = LoggerFactory.getLogger(GeminiPlaceExtractorAdapter.class);

    static final String PROVIDER = "GEMINI";
    static final String PROMPT_VERSION = "v1";

    /** 한 글에서 받을 최대 장소 수 */
    static final int MAX_PLACES = 30;

    private static final BigDecimal MILLION = BigDecimal.valueOf(1_000_000);

    /** 모델이 돌려줄 JSON 모양. address · region은 본문에 없으면 null */
    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "object",
            "properties", Map.of("places", Map.of(
                    "type", "array",
                    "maxItems", MAX_PLACES,
                    "items", Map.of(
                            "type", "object",
                            "properties", Map.of(
                                    "name", Map.of("type", "string"),
                                    "address", Map.of("type", List.of("string", "null")),
                                    "region", Map.of("type", List.of("string", "null")),
                                    "evidence", Map.of("type", "string")),
                            "required", List.of("name", "address", "region", "evidence")))),
            "required", List.of("places"));

    private final GeminiProperties properties;
    private final JsonMapper json;
    private final PaidApiMeter meter;
    /** 처음 호출할 때 만듭니다 (SafeHttpClient와 같은 이유: JDK HttpClient는 만들자마자 스레드를 띄움). */
    private volatile RestClient client;
    private final String systemPrompt;

    public GeminiPlaceExtractorAdapter(GeminiProperties properties, JsonMapper json, PaidApiMeter meter) {
        this.properties = properties;
        this.json = json;
        this.meter = meter;
        this.systemPrompt = loadPrompt();
    }

    private RestClient client() {
        RestClient current = client;
        if (current == null) {
            synchronized (this) {
                current = client;
                if (current == null) {
                    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
                    factory.setReadTimeout(properties.timeout());
                    current = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
                    client = current;
                }
            }
        }
        return current;
    }

    @Override
    public ExtractorInfo info() {
        return new ExtractorInfo(PROVIDER, properties.model(), PROMPT_VERSION);
    }

    @Override
    public ExtractionOutcome extract(String content) {
        if (!properties.hasApiKey()) {
            throw new ImportStepException(ImportFailure.EXTRACTION_UNAVAILABLE, "GEMINI_API_KEY 없음", null);
        }
        return call(content);
    }

    private ExtractionOutcome call(String content) {
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", content)))),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "responseJsonSchema", RESPONSE_SCHEMA,
                        "maxOutputTokens", properties.maxOutputTokens(),
                        "thinkingConfig", Map.of("thinkingLevel", properties.thinkingLevel())));
        var request = client().post()
                    .uri("/v1beta/models/{model}:generateContent", properties.model())
                    .header("x-goog-api-key", properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json.writeValueAsString(body));
        var attempt = meter.acquire(PaidApiMeter.GEMINI)
                .orElseThrow(() -> new ImportStepException(ImportFailure.EXTRACTION_UNAVAILABLE, "월간 사용 한도", null));
        try {
            String response = request.retrieve().body(String.class);
            if (response == null) {
                throw new ImportStepException(ImportFailure.EXTRACTION_FAILED, "빈 응답", null);
            }
            return parse(response);
        } catch (RestClientResponseException e) {
            meter.recordFailure(attempt);
            int status = e.getStatusCode().value();
            log.warn("Gemini 호출 실패: HTTP {}", status);
            throw new ImportStepException(failureFor(status), "HTTP " + status, e);
        } catch (RestClientException e) {
            meter.recordFailure(attempt);
            throw new ImportStepException(ImportFailure.EXTRACTION_FAILED, "연결 실패 · 시간 초과", e);
        } catch (ImportStepException e) {
            meter.recordFailure(attempt);
            throw e;
        } catch (JacksonException e) {
            meter.recordFailure(attempt);
            throw new ImportStepException(ImportFailure.EXTRACTION_FAILED, "응답 형식 오류", e);
        }
    }

    /**
     * HTTP 오류 → 실패 사유. 503(과부하)과 429(호출 한도)는 기다리면 풀리므로 EXTRACTION_BUSY(여러 번 재시도),
     * 그 밖의 5xx는 EXTRACTION_FAILED(1번 재시도), 4xx(키 거절 · 모델 이름 오류)는 다시 해도 같으므로 EXTRACTION_UNAVAILABLE
     */
    static ImportFailure failureFor(int status) {
        if (status == 503 || status == 429) {
            return ImportFailure.EXTRACTION_BUSY;
        }
        return status >= 500 ? ImportFailure.EXTRACTION_FAILED : ImportFailure.EXTRACTION_UNAVAILABLE;
    }

    /** candidates[0]의 생각이 아닌 글자 부분을 이어 붙여 JSON으로 읽습니다. */
    ExtractionOutcome parse(String response) {
        JsonNode root = json.readTree(response);
        JsonNode candidate = root.path("candidates").path(0);
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asString(""));
            }
        }
        String finishReason = candidate.path("finishReason").asString("");
        if (text.isEmpty() || !finishReason.equals("STOP")) {
            throw new ImportStepException(ImportFailure.EXTRACTION_FAILED,
                    "응답 없음 (finishReason=" + finishReason + ", blockReason="
                            + root.path("promptFeedback").path("blockReason").asString("") + ")", null);
        }

        List<ExtractedCandidate> places = new ArrayList<>();
        for (JsonNode place : json.readTree(text.toString()).path("places")) {
            if (places.size() >= MAX_PLACES) {
                break;
            }
            String name = textOrNull(place.path("name"));
            if (name == null) {
                continue;
            }
            places.add(new ExtractedCandidate(name, textOrNull(place.path("address")),
                    textOrNull(place.path("region")), textOrNull(place.path("evidence"))));
        }

        JsonNode usage = root.path("usageMetadata");
        Integer input = intOrNull(usage.path("promptTokenCount"));
        Integer candidatesTokens = intOrNull(usage.path("candidatesTokenCount"));
        Integer thoughts = intOrNull(usage.path("thoughtsTokenCount"));
        Integer output = candidatesTokens == null && thoughts == null
                ? null
                : (candidatesTokens == null ? 0 : candidatesTokens) + (thoughts == null ? 0 : thoughts);
        return new ExtractionOutcome(places, input, output, cost(input, output), text.toString());
    }

    private BigDecimal cost(Integer input, Integer output) {
        BigDecimal in = BigDecimal.valueOf(input == null ? 0 : input).multiply(properties.inputPricePerMillion());
        BigDecimal out = BigDecimal.valueOf(output == null ? 0 : output).multiply(properties.outputPricePerMillion());
        return in.add(out).divide(MILLION, 6, RoundingMode.HALF_UP);
    }

    private static String textOrNull(JsonNode node) {
        if (node == null || !node.isString()) {
            return null;
        }
        String value = node.asString();
        return value.isBlank() ? null : value.strip();
    }

    private static Integer intOrNull(JsonNode node) {
        return node != null && node.isNumber() ? node.asInt() : null;
    }

    private static String loadPrompt() {
        ClassPathResource resource = new ClassPathResource("prompts/place-import/" + PROMPT_VERSION + ".md");
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("프롬프트 파일이 없습니다: " + resource.getPath(), e);
        }
    }
}
