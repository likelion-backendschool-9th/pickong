package com.pickong.analytics.adapter.out.external;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.analytics.application.dto.ReturningEngagementReport.Page;
import com.pickong.analytics.application.dto.ReturningEngagementReport.Status;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class Ga4ReturningEngagementAdapterTest {
    private static final LocalDate FROM = LocalDate.of(2026, 11, 7);
    private static final LocalDate TO = LocalDate.of(2026, 12, 6);
    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void requestsTheReturningAudienceForTheServiceHost() {
        var adapter = new Ga4ReturningEngagementAdapter(json, "", "", "https://example.com");
        var request = json.valueToTree(adapter.reportRequest(FROM, TO));
        var filters = request.at("/dimensionFilter/andGroup/expressions");

        assertThat(filters.at("/0/filter/fieldName").asText()).isEqualTo("newVsReturning");
        assertThat(filters.at("/0/filter/stringFilter/value").asText()).isEqualTo("returning");
        assertThat(filters.at("/1/filter/stringFilter/value").asText()).isEqualTo("example.com");
        assertThat(request.at("/metrics/1/expression").asText()).isEqualTo("userEngagementDuration/activeUsers");
        assertThat(request.at("/metrics/2/name").asText()).isEqualTo("userEngagementDuration");
        assertThat(request.at("/orderBys/0/metric/metricName").asText()).isEqualTo("userEngagementDuration");
        assertThat(request.at("/orderBys/0/desc").asBoolean()).isTrue();
        assertThat(request.path("limit").asText()).isEqualTo("10");
    }

    @Test
    void readsRankedRowsWithoutReturningPrivatePaths() {
        var response = json.readTree("""
                {
                  "metadata": {"subjectToThresholding": true},
                  "rows": [
                    {"dimensionValues": [{"value": "/map"}],
                     "metricValues": [{"value": "12"}, {"value": "89.5"}, {"value": "1074"}]},
                    {"dimensionValues": [{"value": "/messages/private-room"}],
                     "metricValues": [{"value": "2"}, {"value": "65"}, {"value": "130"}]},
                    {"dimensionValues": [{"value": "/"}],
                     "metricValues": [{"value": "5"}, {"value": "14"}, {"value": "70"}]}
                  ]
                }
                """);

        var report = Ga4ReturningEngagementAdapter.readReport(FROM, TO, response);
        assertThat(report.status()).isEqualTo(Status.AVAILABLE);
        assertThat(report.limited()).isTrue();
        assertThat(report.pages()).containsExactly(new Page("/map", 12, 89.5, 1074), new Page("/", 5, 14, 70));
    }
}
