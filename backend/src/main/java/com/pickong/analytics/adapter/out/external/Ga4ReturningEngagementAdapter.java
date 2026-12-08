package com.pickong.analytics.adapter.out.external;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.auth.oauth2.ServiceAccountCredentials;
import com.pickong.analytics.application.dto.ReturningEngagementReport;
import com.pickong.analytics.application.dto.ReturningEngagementReport.Page;
import com.pickong.analytics.application.dto.ReturningEngagementReport.Status;
import com.pickong.analytics.application.port.out.ReturningEngagementPort;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
class Ga4ReturningEngagementAdapter implements ReturningEngagementPort {
    private static final Logger log = LoggerFactory.getLogger(Ga4ReturningEngagementAdapter.class);
    private static final String READ_SCOPE = "https://www.googleapis.com/auth/analytics.readonly";
    private static final Duration TIMEOUT = Duration.ofSeconds(5);
    private static final String AVERAGE_METRIC = "averageEngagementTime";
    // 사용자명, 메시지, 결제 정보가 들어갈 수 있는 경로는 조회하지 않습니다.
    private static final Pattern REPORTABLE_PAGE = Pattern.compile(
            "^/(?:feed|map|search|collections|plans|notifications|login|signup|tags"
            + "|posts/new|places/(?:new|mine)|collections/new|plans/new"
            + "|(?:posts|places|collections|plans)/[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12})?$");

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
    private final JsonMapper json;
    private final String propertyId;
    private final String credentialsBase64;
    private final String hostname;
    private GoogleCredentials credentials;

    Ga4ReturningEngagementAdapter(
            JsonMapper json,
            @Value("${pickong.analytics.ga4.property-id:}") String propertyId,
            @Value("${pickong.analytics.ga4.credentials-base64:}") String credentialsBase64,
            @Value("${pickong.frontend.base-url}") String frontendBaseUrl
    ) {
        this.json = json;
        this.propertyId = propertyId.strip();
        this.credentialsBase64 = credentialsBase64.strip();
        this.hostname = URI.create(frontendBaseUrl).getHost();
    }

    @Override
    public ReturningEngagementReport fetch(LocalDate from, LocalDate to) {
        if (propertyId.isEmpty() && credentialsBase64.isEmpty()) {
            return new ReturningEngagementReport(from, to, Status.NOT_CONFIGURED, false, List.of());
        }
        if (!propertyId.matches("[0-9]+") || credentialsBase64.isEmpty() || hostname == null) {
            log.warn("GA4 속성 ID, 인증 정보 또는 프론트 주소 설정을 확인하세요.");
            return unavailable(from, to);
        }

        try {
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create("https://analyticsdata.googleapis.com/v1beta/properties/" + propertyId + ":runReport"))
                    .timeout(TIMEOUT)
                    .header("Authorization", "Bearer " + accessToken())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(reportRequest(from, to))))
                    .build();
            var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() == 200) {
                return readReport(from, to, json.readTree(response.body()));
            }
            log.warn("GA4 재방문 참여 시간 조회 실패: HTTP {}", response.statusCode());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException | tools.jackson.core.JacksonException e) {
            log.warn("GA4 재방문 참여 시간 조회 실패: {}", e.getClass().getSimpleName());
        }
        return unavailable(from, to);
    }

    private String accessToken() throws IOException {
        if (credentials == null) {
            byte[] key = Base64.getDecoder().decode(credentialsBase64);
            credentials = ServiceAccountCredentials.fromStream(new ByteArrayInputStream(key))
                    .createScoped(List.of(READ_SCOPE));
        }
        credentials.refreshIfExpired();
        return credentials.getAccessToken().getTokenValue();
    }

    Map<String, Object> reportRequest(LocalDate from, LocalDate to) {
        return Map.of(
                "dateRanges", List.of(Map.of("startDate", from.toString(), "endDate", to.toString())),
                "dimensions", List.of(Map.of("name", "pagePath")),
                "metrics", List.of(Map.of("name", "activeUsers"),
                        Map.of("name", AVERAGE_METRIC, "expression", "userEngagementDuration/activeUsers"),
                        Map.of("name", "userEngagementDuration")),
                "dimensionFilter", Map.of("andGroup", Map.of("expressions", List.of(
                        dimensionFilter("newVsReturning", "EXACT", "returning"),
                        dimensionFilter("hostName", "EXACT", hostname),
                        dimensionFilter("pagePath", "FULL_REGEXP", REPORTABLE_PAGE.pattern())))),
                "metricFilter", Map.of("filter", Map.of("fieldName", "activeUsers",
                        "numericFilter", Map.of("operation", "GREATER_THAN", "value", Map.of("int64Value", "0")))),
                "orderBys", List.of(Map.of("metric", Map.of("metricName", "userEngagementDuration"), "desc", true),
                        Map.of("metric", Map.of("metricName", "activeUsers"), "desc", true),
                        Map.of("dimension", Map.of("dimensionName", "pagePath"))),
                "limit", "10");
    }

    static ReturningEngagementReport readReport(LocalDate from, LocalDate to, JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new IllegalArgumentException("Unexpected GA4 response");
        }
        List<Page> pages = new ArrayList<>();
        for (JsonNode row : body.path("rows")) {
            String path = row.path("dimensionValues").path(0).path("value").asText();
            if (!REPORTABLE_PAGE.matcher(path).matches()) {
                continue;
            }
            JsonNode metrics = row.path("metricValues");
            long users = Long.parseLong(metrics.path(0).path("value").asText());
            double average = Double.parseDouble(metrics.path(1).path("value").asText());
            double total = Double.parseDouble(metrics.path(2).path("value").asText());
            if (users > 0 && Double.isFinite(average) && average >= 0 && Double.isFinite(total) && total >= 0) {
                pages.add(new Page(path, users, average, total));
            }
        }
        JsonNode metadata = body.path("metadata");
        boolean limited = metadata.path("subjectToThresholding").asBoolean()
                || metadata.path("dataLossFromOtherRow").asBoolean()
                || metadata.path("samplingMetadatas").size() > 0;
        return new ReturningEngagementReport(from, to, Status.AVAILABLE, limited, List.copyOf(pages));
    }

    private static Map<String, Object> dimensionFilter(String name, String matchType, String value) {
        return Map.of("filter", Map.of("fieldName", name,
                "stringFilter", Map.of("matchType", matchType, "value", value, "caseSensitive", true)));
    }

    private static ReturningEngagementReport unavailable(LocalDate from, LocalDate to) {
        return new ReturningEngagementReport(from, to, Status.UNAVAILABLE, false, List.of());
    }
}
