package com.pickong.route.adapter.out.external.directions;

import com.pickong.common.domain.GeoPoint;
import com.pickong.monitoring.application.port.in.PaidApiMeter;
import com.pickong.route.application.port.out.WalkingRoutePort;
import com.pickong.route.application.port.out.WalkingRouteResult;
import com.pickong.route.domain.vo.TravelLeg;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * 카카오맵 도보 경로 조회 (#405). {@code GET https://dapi.kakao.com/v2/routing/walk}, 카카오디벨로퍼스 REST API 키.
 * <ul>
 *   <li>좌표는 x = 경도, y = 위도(WGS84, 기본값). 경로 방식은 기본값(넓은 길 우선)</li>
 *   <li>응답의 {@code route.properties.totalTime}(초) · {@code totalDistance}(m)와, 단계마다의 {@code path.points}([x, y])를 이어 경로로 씁니다</li>
 *   <li>{@code status}가 OK가 아니면(너무 멂 · 근처 길 없음 · 결과 없음 등) NO_ROUTE, 호출이 실패하면 FAILED. 부르는 쪽이 어림값으로 채웁니다</li>
 *   <li>무료 쿼터를 다 쓰면(400, code -10) 그날(한국 시간)이 끝날 때까지 부르지 않습니다</li>
 * </ul>
 * 하루 1,000건 무료(개발자 계정에서 처음 켠 앱), 넘으면 건당 10원입니다.
 */
@Component
@EnableConfigurationProperties(KakaoWalkingProperties.class)
public class KakaoWalkingRouteAdapter implements WalkingRoutePort {

    private static final Logger log = LoggerFactory.getLogger(KakaoWalkingRouteAdapter.class);
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final String OK = "OK";
    private static final int QUOTA_EXCEEDED = -10;

    private final KakaoWalkingProperties properties;
    private final JsonMapper json;
    private final Clock clock;
    private final PaidApiMeter meter;
    private volatile RestClient client;
    /** 쿼터를 다 써서 부르지 않는 마지막 시각. 없으면 null */
    private volatile Instant pausedUntil;

    public KakaoWalkingRouteAdapter(KakaoWalkingProperties properties, JsonMapper json, Clock clock, PaidApiMeter meter) {
        this.properties = properties;
        this.json = json;
        this.clock = clock;
        this.meter = meter;
    }

    @Override
    public boolean enabled() {
        Instant paused = pausedUntil;
        return properties.hasKey() && (paused == null || !clock.instant().isBefore(paused));
    }

    @Override
    public WalkingRouteResult walk(GeoPoint from, GeoPoint to) {
        if (!enabled()) {
            return WalkingRouteResult.failed();
        }
        var request = client().get()
                    .uri(b -> b.path("/v2/routing/walk")
                            .queryParam("start_x", from.longitude())
                            .queryParam("start_y", from.latitude())
                            .queryParam("end_x", to.longitude())
                            .queryParam("end_y", to.latitude())
                            .build())
                    .header("Authorization", "KakaoAK " + properties.restApiKey());
        var attempt = meter.acquire(PaidApiMeter.KAKAO_WALK);
        if (attempt.isEmpty()) {
            return WalkingRouteResult.failed();
        }
        try {
            String body = request.retrieve().body(String.class);
            var result = body == null ? WalkingRouteResult.failed() : parse(body, from, to);
            if (result.status() == WalkingRouteResult.Status.FAILED) {
                meter.recordFailure(attempt.get());
            }
            return result;
        } catch (RestClientResponseException e) {
            meter.recordFailure(attempt.get());
            if (quotaExceeded(e.getResponseBodyAsString())) {
                pausedUntil = LocalDate.now(clock.withZone(KOREA)).plusDays(1).atStartOfDay(KOREA).toInstant();
                log.warn("카카오맵 도보 경로 무료 쿼터를 다 써서 {}까지 직선거리 어림값만 씁니다", pausedUntil);
            } else {
                log.warn("카카오맵 도보 경로 호출 실패: HTTP {}", e.getStatusCode());
            }
            return WalkingRouteResult.failed();
        } catch (RestClientException | JacksonException e) {
            meter.recordFailure(attempt.get());
            log.warn("카카오맵 도보 경로 호출 실패 ({})", e.getClass().getSimpleName());
            return WalkingRouteResult.failed();
        }
    }

    WalkingRouteResult parse(String body, GeoPoint from, GeoPoint to) {
        JsonNode root = json.readTree(body);
        String status = root.path("status").asString("");
        if (!OK.equals(status)) {
            log.debug("카카오맵 도보 경로 없음: {}", status);
            return status.isEmpty() ? WalkingRouteResult.failed() : WalkingRouteResult.noRoute();
        }
        JsonNode summary = root.path("route").path("properties");
        int seconds = summary.path("totalTime").asInt(-1);
        int meters = summary.path("totalDistance").asInt(-1);
        if (seconds < 0 || meters < 0) {
            return WalkingRouteResult.failed();
        }
        List<GeoPoint> path = new ArrayList<>();
        path.add(from);
        for (JsonNode leg : root.path("route").path("legs")) {
            for (JsonNode step : leg.path("steps")) {
                for (JsonNode point : step.path("path").path("points")) {
                    add(path, new GeoPoint(point.path(1).asDouble(), point.path(0).asDouble()));
                }
            }
        }
        add(path, to);
        int minutes = (int) Math.max(1, Math.round(seconds / 60.0));
        return WalkingRouteResult.found(new TravelLeg(minutes, meters, false, path));
    }

    /** 바로 앞 점과 같으면 넣지 않습니다 (단계가 바뀌는 곳에서 같은 점이 두 번 옴) */
    private static void add(List<GeoPoint> path, GeoPoint point) {
        if (path.isEmpty() || !path.get(path.size() - 1).equals(point)) {
            path.add(point);
        }
    }

    private boolean quotaExceeded(String body) {
        try {
            return json.readTree(body).path("code").asInt(0) == QUOTA_EXCEEDED;
        } catch (JacksonException e) {
            return false;
        }
    }

    private RestClient client() {
        RestClient current = client;
        if (current == null) {
            synchronized (this) {
                current = client;
                if (current == null) {
                    JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(
                            HttpClient.newBuilder().connectTimeout(properties.timeout()).build());
                    factory.setReadTimeout(properties.timeout());
                    current = RestClient.builder().baseUrl(properties.baseUrl()).requestFactory(factory).build();
                    client = current;
                }
            }
        }
        return current;
    }
}
