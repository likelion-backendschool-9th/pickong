package com.pickong.route.adapter.out.external.directions;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.port.out.WalkingRouteResult;
import com.pickong.route.application.port.out.WalkingRouteResult.Status;
import com.pickong.route.domain.vo.TravelLeg;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import com.pickong.monitoring.application.port.in.PaidApiMeter;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * 카카오맵 도보 경로 조회 응답을 흉내 내는 로컬 HTTP 서버로 요청 모양 · 응답 읽기 · 실패 처리를 확인합니다. 실제 API는 부르지 않습니다.
 * 응답 예시는 카카오디벨로퍼스 문서(카카오맵 REST API > 도보 경로 조회)의 필드를 따릅니다.
 */
class KakaoWalkingRouteAdapterTest {

    private static final GeoPoint FROM = new GeoPoint(37.5446, 127.0559);
    private static final GeoPoint TO = new GeoPoint(37.5470, 127.0600);
    /** 2026-12-04 15:00 (한국 시간) */
    private static final Instant NOW = Instant.parse("2026-12-04T06:00:00Z");

    private HttpServer server;
    private int status;
    private String response;
    private final List<String> queries = new ArrayList<>();
    private final List<String> authorizations = new ArrayList<>();
    private Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v2/routing/walk", this::respond);
        server.start();
        status = 200;
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    @DisplayName("x = 경도, y = 위도로 묻고 KakaoAK 키를 보냄. 초 → 분(반올림), 단계 좌표를 [x, y] → 위도 · 경도로 이어 경로로")
    void found() {
        response = ok(754, 610, "[[127.0559,37.5446],[127.0570,37.5450]]", "[[127.0570,37.5450],[127.0600,37.5470]]");

        WalkingRouteResult result = adapter("rest-key").walk(FROM, TO);

        assertThat(result.status()).isEqualTo(Status.FOUND);
        TravelLeg leg = result.leg();
        assertThat(leg.minutes()).isEqualTo(10);
        assertThat(leg.meters()).isEqualTo(754);
        assertThat(leg.estimated()).isFalse();
        assertThat(leg.path()).containsExactly(FROM, new GeoPoint(37.5450, 127.0570), TO);
        assertThat(queries.get(0)).contains("start_x=127.0559", "start_y=37.5446", "end_x=127.06", "end_y=37.547");
        assertThat(authorizations).containsExactly("KakaoAK rest-key");
    }

    @Test
    @DisplayName("아주 짧은 길도 1분 (0분으로 보이지 않게)")
    void atLeastOneMinute() {
        response = ok(20, 15, "[[127.0559,37.5446],[127.0600,37.5470]]");

        assertThat(adapter("k").walk(FROM, TO).leg().minutes()).isEqualTo(1);
    }

    @Test
    @DisplayName("status가 OK가 아니면(너무 멂 · 근처 길 없음 · 결과 없음) NO_ROUTE (캐시해도 되는 답)")
    void notFound() {
        for (String s : List.of("TOO_FAR_AWAY", "START_LINK_NOT_FOUND", "END_LINK_NOT_FOUND", "ROUTE_RESULT_NOT_FOUND", "SAME_POINT")) {
            response = "{\"status\":\"" + s + "\"}";
            assertThat(adapter("k").walk(FROM, TO).status()).as(s).isEqualTo(Status.NO_ROUTE);
        }
    }

    @Test
    @DisplayName("키가 없으면 부르지 않음")
    void noKey() {
        KakaoWalkingRouteAdapter adapter = adapter("");

        assertThat(adapter.enabled()).isFalse();
        assertThat(adapter.walk(FROM, TO).status()).isEqualTo(Status.FAILED);
        assertThat(queries).isEmpty();
    }

    @Test
    @DisplayName("무료 쿼터를 다 쓰면(400, code -10) 그날(한국 시간)이 끝날 때까지 부르지 않고, 다음 날 다시 부름")
    void quotaExceeded() {
        status = 400;
        response = "{\"code\":-10,\"msg\":\"API limit has been exceeded.\"}";
        KakaoWalkingRouteAdapter adapter = adapter("k");

        assertThat(adapter.walk(FROM, TO).status()).isEqualTo(Status.FAILED);
        assertThat(adapter.enabled()).isFalse();
        assertThat(adapter.walk(FROM, TO).status()).isEqualTo(Status.FAILED);
        assertThat(queries).hasSize(1);

        clock = Clock.fixed(Instant.parse("2026-12-04T14:59:59Z"), ZoneOffset.UTC); // 12-04 23:59:59 (한국 시간)
        assertThat(adapter.enabled()).isFalse();
        clock = Clock.fixed(Instant.parse("2026-12-04T15:00:00Z"), ZoneOffset.UTC); // 12-05 00:00 (한국 시간)
        assertThat(adapter.enabled()).isTrue();
    }

    @Test
    @DisplayName("다른 오류(키가 틀림 등)는 그 호출만 FAILED(캐시하지 않음)이고 계속 부름")
    void otherError() {
        status = 401;
        response = "{\"code\":-401,\"msg\":\"wrong appKey\"}";
        KakaoWalkingRouteAdapter adapter = adapter("k");

        assertThat(adapter.walk(FROM, TO).status()).isEqualTo(Status.FAILED);
        assertThat(adapter.enabled()).isTrue();
    }

    @Test
    @DisplayName("응답이 JSON이 아니면 FAILED")
    void brokenBody() {
        response = "<html>oops</html>";

        assertThat(adapter("k").walk(FROM, TO).status()).isEqualTo(Status.FAILED);
    }

    // ── helpers ──────────────────────────────

    /** 테스트 중에 clock 필드를 바꾸면 그 시각을 따르는 시계 */
    private KakaoWalkingRouteAdapter adapter(String key) {
        KakaoWalkingProperties properties = new KakaoWalkingProperties(key, "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(3));
        PaidApiMeter meter = org.mockito.Mockito.mock(PaidApiMeter.class);
        org.mockito.Mockito.when(meter.acquire(PaidApiMeter.KAKAO_WALK))
                .thenReturn(java.util.Optional.of(new PaidApiMeter.Attempt(PaidApiMeter.KAKAO_WALK, "2026-12")));
        return new KakaoWalkingRouteAdapter(properties, JsonMapper.builder().build(), new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return clock.withZone(zone);
            }

            @Override
            public Instant instant() {
                return clock.instant();
            }
        }, meter);
    }

    private void respond(HttpExchange exchange) throws IOException {
        queries.add(URLDecoder.decode(exchange.getRequestURI().getRawQuery(), StandardCharsets.UTF_8));
        authorizations.add(exchange.getRequestHeaders().getFirst("Authorization"));
        byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String ok(int meters, int seconds, String... stepPaths) {
        StringBuilder steps = new StringBuilder();
        for (String points : stepPaths) {
            if (!steps.isEmpty()) {
                steps.append(',');
            }
            steps.append("""
                    {"properties":{"distance":10,"guidance":"직진","time":10,"x":127.0,"y":37.5},"path":{"points":%s}}
                    """.formatted(points));
        }
        return """
                {"status":"OK","route":{"properties":{"totalDistance":%d,"totalTime":%d,"landingUrl":"https://map.kakao.com"},
                 "legs":[{"properties":{"distance":%d,"time":%d},"steps":[%s]}]}}
                """.formatted(meters, seconds, meters, seconds, steps);
    }
}
