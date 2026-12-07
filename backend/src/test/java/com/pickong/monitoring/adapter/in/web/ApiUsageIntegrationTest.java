package com.pickong.monitoring.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.domain.GeoPoint;
import com.pickong.monitoring.application.port.in.PaidApiMeter;
import com.pickong.monitoring.application.port.out.AlertPort;
import com.pickong.monitoring.application.service.ApiUsageAlertDispatcher;
import com.pickong.placeimport.adapter.out.external.llm.GeminiPlaceExtractorAdapter;
import com.pickong.placeimport.adapter.out.external.llm.GeminiProperties;
import com.pickong.placeimport.application.port.out.ImportStepException;
import com.pickong.route.adapter.out.external.cache.InMemoryTravelLegCacheAdapter;
import com.pickong.route.adapter.out.external.directions.KakaoWalkingProperties;
import com.pickong.route.adapter.out.external.directions.KakaoWalkingRouteAdapter;
import com.pickong.route.application.service.TravelTimeQueryService;
import com.pickong.route.application.service.WalkingRouteProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import tools.jackson.databind.json.JsonMapper;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.monitoring.application.port.in.ApiUsageUseCase;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest(properties = "pickong.monitoring.api-usage-alert-delay-ms=3600000")
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ApiUsageIntegrationTest.TestClockConfig.class})
class ApiUsageIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired ApiUsageUseCase usage;
    @Autowired PlatformTransactionManager transactions;
    @Autowired PaidApiMeter meter;
    @Autowired ApiUsageAlertDispatcher dispatcher;
    @Autowired MutableClock clock;
    @MockitoBean AlertPort alerts;

    private final List<Long> admins = new ArrayList<>();

    @BeforeEach
    void setClock() {
        clock.set("2026-12-07T03:00:00Z");
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM api_usage_alerts");
        jdbc.update("DELETE FROM api_usage_days");
        jdbc.update("DELETE FROM api_usage_months");
        jdbc.update("UPDATE api_usage_policies SET monthly_limit = NULL, block_on_limit = FALSE");
        for (long id : admins) {
            jdbc.update("DELETE FROM admin_action_logs WHERE admin_id = ?", id);
            jdbc.update("DELETE FROM admins WHERE id = ?", id);
        }
    }

    @Test
    void requiresAnActiveOperatorAndListsBothApisWithNoDefaultBlock() throws Exception {
        long operator = admin("OPERATOR");
        mvc.perform(get("/api/v1/admin/api-usage").servletPath("/api/v1")).andExpect(status().isUnauthorized());
        // 운영 상태와 같이 스태프는 볼 수 없습니다 (#502)
        mvc.perform(as(admin("STAFF"), get("/api/v1/admin/api-usage"))).andExpect(status().isForbidden());
        mvc.perform(as(operator, get("/api/v1/admin/api-usage"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.alertConfigured").value(false))
                .andExpect(jsonPath("$.apis.length()").value(2))
                .andExpect(jsonPath("$.apis[0].id").value("gemini"))
                .andExpect(jsonPath("$.apis[0].month").value(0))
                .andExpect(jsonPath("$.apis[0].monthlyLimit").doesNotExist())
                .andExpect(jsonPath("$.apis[0].blockOnLimit").value(false))
                .andExpect(jsonPath("$.apis[0].daily.length()").value(7))
                .andExpect(jsonPath("$.apis[1].id").value("kakao-walk"));
        jdbc.update("UPDATE admins SET status = 'DISABLED' WHERE id = ?", operator);
        mvc.perform(as(operator, get("/api/v1/admin/api-usage"))).andExpect(status().isUnauthorized());
    }

    @Test
    void enforcesSuperAdminCsrfAndLimitValidation() throws Exception {
        long superAdmin = admin("SUPER_ADMIN");
        String body = "{\"monthlyLimit\":2,\"blockOnLimit\":true}";
        mvc.perform(as(admin("OPERATOR"), change("gemini", body)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(as(admin("STAFF"), change("gemini", body)).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(as(superAdmin, change("gemini", body))).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("INVALID_CSRF_TOKEN"));
        mvc.perform(as(superAdmin, change("missing", body)).with(csrf())).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("API_USAGE_NOT_FOUND"));
        for (String invalid : List.of(
                "{\"monthlyLimit\":null,\"blockOnLimit\":true}",
                "{\"monthlyLimit\":0,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":10000001,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":18446744073709551617,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":1.5,\"blockOnLimit\":false}",
                "{\"monthlyLimit\":2,\"blockOnLimit\":\"false\"}")) {
            mvc.perform(as(superAdmin, change("gemini", invalid)).with(csrf())).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        mvc.perform(as(superAdmin, change("gemini", body)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("gemini"))
                .andExpect(jsonPath("$.monthlyLimit").value(2))
                .andExpect(jsonPath("$.blockOnLimit").value(true));
        assertThat(jdbc.queryForObject("""
                SELECT detail FROM admin_action_logs WHERE admin_id = ? AND action_type = 'ADMIN_API_USAGE_LIMIT_CHANGE'
                """, String.class, superAdmin)).contains("api=gemini", "monthlyLimit=null->2", "blockOnLimit=false->true");
    }

    @Test
    void rolledBackLimitChangeLeavesPolicyAndAuditUnchanged() {
        long admin = admin("SUPER_ADMIN");
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            usage.updateLimit(admin, "gemini", 5, true);
            status.setRollbackOnly();
        });
        assertThat(usage.list(admin).apis().getFirst().monthlyLimit()).isNull();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE admin_id = ?", Long.class, admin)).isZero();
    }

    @Test
    void databaseEnforcesPolicyBoundsAndPeriodKeys() {
        assertThatThrownBy(() -> jdbc.update("UPDATE api_usage_policies SET block_on_limit = TRUE WHERE api_id = 'gemini'"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO api_usage_months (api_id, year_month) VALUES ('gemini', '2026-13')"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        jdbc.update("INSERT INTO api_usage_days (api_id, usage_date, call_count) VALUES ('gemini', DATE '2026-12-07', 1)");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO api_usage_days (api_id, usage_date, call_count) VALUES ('gemini', DATE '2026-12-07', 2)"))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    @Test
    void blockingIsAtomicAndOffKeepsCounting() throws Exception {
        long admin = admin("SUPER_ADMIN");
        usage.updateLimit(admin, PaidApiMeter.GEMINI, 5, true);
        try (var workers = Executors.newFixedThreadPool(8)) {
            var futures = workers.invokeAll(java.util.Collections.nCopies(20,
                    (Callable<Boolean>) () -> meter.acquire(PaidApiMeter.GEMINI).isPresent()), 30, TimeUnit.SECONDS);
            int allowed = 0;
            for (var future : futures) {
                if (future.get()) {
                    allowed++;
                }
            }
            assertThat(allowed).isEqualTo(5);
        }
        var gemini = usage.list(admin).apis().getFirst();
        assertThat(gemini.today()).isEqualTo(5);
        assertThat(gemini.month()).isEqualTo(5);
        assertThat(gemini.blocked()).isTrue();

        usage.updateLimit(admin, PaidApiMeter.GEMINI, 5, false);
        assertThat(meter.acquire(PaidApiMeter.GEMINI)).isPresent();
        assertThat(usage.list(admin).apis().getFirst().month()).isEqualTo(6);
    }

    @Test
    void seoulRolloverAndOuterRollbackDoNotLoseAttemptsOrMisattributeFailures() {
        long admin = admin("SUPER_ADMIN");
        clock.set("2026-12-31T14:59:59Z");
        PaidApiMeter.Attempt december = new TransactionTemplate(transactions).execute(status -> {
            var attempt = meter.acquire(PaidApiMeter.GEMINI).orElseThrow();
            status.setRollbackOnly();
            return attempt;
        });
        assertThat(december.month()).isEqualTo("2026-12");
        assertThat(usage.list(admin).apis().getFirst().today()).isEqualTo(1);

        clock.set("2026-12-31T15:00:00Z");
        var january = meter.acquire(PaidApiMeter.GEMINI).orElseThrow();
        meter.recordFailure(december);
        assertThat(january.month()).isEqualTo("2027-01");
        var current = usage.list(admin).apis().getFirst();
        assertThat(current.month()).isEqualTo(1);
        assertThat(current.failedMonth()).isZero();
        assertThat(current.daily().get(5).count()).isEqualTo(1);
        assertThat(current.daily().getLast().date()).isEqualTo("2027-01-01");
        assertThat(jdbc.queryForObject("""
                SELECT failed_count FROM api_usage_months WHERE api_id = 'gemini' AND year_month = '2026-12'
                """, Integer.class)).isEqualTo(1);
    }

    @Test
    void queuesBothThresholdsRetriesFailuresAndNeverSendsWithoutAWebhook() {
        long admin = admin("SUPER_ADMIN");
        usage.updateLimit(admin, PaidApiMeter.GEMINI, 5, false);
        for (int i = 0; i < 5; i++) {
            assertThat(meter.acquire(PaidApiMeter.GEMINI)).isPresent();
        }
        dispatcher.dispatchPending();
        verify(alerts, never()).send(anyString());

        when(alerts.isConfigured()).thenReturn(true);
        when(alerts.send(anyString())).thenReturn(false).thenThrow(new IllegalStateException("fixture delivery failure"));
        dispatcher.dispatchPending();
        verify(alerts, times(2)).send(anyString());
        assertThat(usage.list(admin).apis().getFirst().alerts()).isEmpty();
        assertThat(usage.list(admin).apis().getFirst().month()).isEqualTo(5);

        doReturn(true).when(alerts).send(anyString());
        clock.set("2026-12-07T03:01:00Z");
        dispatcher.dispatchPending();
        dispatcher.dispatchPending();
        verify(alerts, times(2)).send(contains("80%"));
        verify(alerts, times(2)).send(contains("100%"));
        assertThat(usage.list(admin).apis().getFirst().alerts()).hasSize(2);
    }

    @Test
    void simultaneousDispatchersDoNotSendTheSameThreshold() throws Exception {
        long admin = admin("SUPER_ADMIN");
        usage.updateLimit(admin, PaidApiMeter.GEMINI, 5, false);
        for (int i = 0; i < 4; i++) {
            meter.acquire(PaidApiMeter.GEMINI);
        }
        when(alerts.isConfigured()).thenReturn(true);
        var sending = new CountDownLatch(1);
        var released = new CountDownLatch(1);
        when(alerts.send(anyString())).thenAnswer(invocation -> {
            sending.countDown();
            return released.await(10, TimeUnit.SECONDS);
        });
        try (var workers = Executors.newFixedThreadPool(2)) {
            var first = workers.submit(dispatcher::dispatchPending);
            try {
                assertThat(sending.await(10, TimeUnit.SECONDS)).isTrue();
                workers.submit(dispatcher::dispatchPending).get(10, TimeUnit.SECONDS);
                verify(alerts, times(1)).send(anyString());
            } finally {
                released.countDown();
            }
            first.get(10, TimeUnit.SECONDS);
        }
        assertThat(usage.list(admin).apis().getFirst().alerts()).hasSize(1);
    }

    @Test
    void providerAttemptsRetriesAndWalkingCacheUseTheRealMeter() throws Exception {
        long admin = admin("SUPER_ADMIN");
        var geminiRequests = new AtomicInteger();
        var walkingRequests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/", exchange -> {
            exchange.getRequestBody().readAllBytes();
            if (geminiRequests.incrementAndGet() == 1) {
                respond(exchange, 503, "{}");
            } else {
                respond(exchange, 200, """
                    {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{\\"places\\":[]}"}]}}]}
                    """);
            }
        });
        server.createContext("/v2/routing/walk", exchange -> {
            walkingRequests.incrementAndGet();
            respond(exchange, 200, """
                    {"status":"OK","route":{"properties":{"totalDistance":500,"totalTime":420},"legs":[]}}
                    """);
        });
        server.start();
        try {
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            var json = JsonMapper.builder().build();
            var noKey = new GeminiPlaceExtractorAdapter(new GeminiProperties("", null, base, Duration.ofSeconds(5),
                    null, null, null, null), json, meter);
            assertThatThrownBy(() -> noKey.extract("example")).isInstanceOf(ImportStepException.class);
            var gemini = new GeminiPlaceExtractorAdapter(new GeminiProperties("local", null, base, Duration.ofSeconds(5),
                    null, null, null, null), json, meter);
            assertThatThrownBy(() -> gemini.extract("example")).isInstanceOf(ImportStepException.class);
            gemini.extract("example");
            usage.updateLimit(admin, PaidApiMeter.GEMINI, 2, true);
            assertThatThrownBy(() -> gemini.extract("blocked")).isInstanceOf(ImportStepException.class);
            assertThat(geminiRequests).hasValue(2);
            assertThat(usage.list(admin).apis().getFirst().month()).isEqualTo(2);
            assertThat(usage.list(admin).apis().getFirst().failedMonth()).isEqualTo(1);

            var walk = new KakaoWalkingRouteAdapter(new KakaoWalkingProperties("local", base, Duration.ofSeconds(5)),
                    json, clock, meter);
            var walkingProps = new WalkingRouteProperties(null, null, null, null);
            var route = new TravelTimeQueryService(walk, new InMemoryTravelLegCacheAdapter(clock, walkingProps), walkingProps);
            var points = List.of(new GeoPoint(37.5, 127.0), new GeoPoint(37.504, 127.001));
            route.matrix(points, true);
            route.matrix(points, true);
            assertThat(walkingRequests).hasValue(1);
            assertThat(usage.list(admin).apis().getLast().month()).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] data = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, data.length);
        try (var output = exchange.getResponseBody()) {
            output.write(data);
        }
    }

    @TestConfiguration
    static class TestClockConfig {
        @Bean
        @Primary
        MutableClock usageTestClock() {
            return new MutableClock(new AtomicReference<>(Instant.parse("2026-12-07T03:00:00Z")), ZoneId.of("UTC"));
        }
    }

    static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;
        private final ZoneId zone;

        MutableClock(AtomicReference<Instant> now, ZoneId zone) {
            this.now = now;
            this.zone = zone;
        }

        void set(String instant) {
            now.set(Instant.parse(instant));
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(now, zone);
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    }

    private MockHttpServletRequestBuilder change(String apiId, String body) {
        return put("/api/v1/admin/api-usage/" + apiId + "/limit").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private MockHttpServletRequestBuilder as(long id, MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new AdminPrincipal(id), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
    }

    private long admin(String role) {
        long id = jdbc.queryForObject("""
                INSERT INTO admins (username,password_hash,role,status) VALUES (?,'fixture',?,'ACTIVE') RETURNING id
                """, Long.class, "usage-" + UUID.randomUUID(), role);
        admins.add(id);
        return id;
    }
}
