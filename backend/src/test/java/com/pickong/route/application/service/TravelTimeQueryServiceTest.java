package com.pickong.route.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.adapter.out.external.cache.InMemoryTravelLegCacheAdapter;
import com.pickong.route.application.dto.TravelLegResult;
import com.pickong.route.application.dto.TravelMatrixResult;
import com.pickong.route.application.port.out.WalkingRoutePort;
import com.pickong.route.application.port.out.WalkingRouteResult;
import com.pickong.route.domain.policy.StraightLineEstimator;
import com.pickong.route.domain.vo.TravelLeg;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 이동 시간 표 · 구간 규칙 (#405 · #416): 2km 넘으면 어림값, 캐시(길 없음은 짧게), 호출 상한, 실패 · 시간 초과 시 어림값,
 * 부르지 않기로 한 표 · 구간은 캐시 · 어림값만. 외부 API는 가짜로 바꿉니다.
 */
class TravelTimeQueryServiceTest {

    /** 위도 37.5 한 줄: 경도 0.001° ≈ 88m(× 1.3 ≈ 115m) */
    private static final GeoPoint A = new GeoPoint(37.5, 127.000);
    private static final GeoPoint B = new GeoPoint(37.5, 127.005);
    private static final GeoPoint C = new GeoPoint(37.5, 127.010);
    /** A에서 약 3.4km(× 1.3) — 걸어갈 만한 거리를 넘음 */
    private static final GeoPoint FAR = new GeoPoint(37.5, 127.030);

    /** 직선 어림의 2배 시간이 걸린다고 답하는 가짜 도보 길찾기. 중간 점 하나를 넣어 실제 길처럼 */
    static class FakeWalking implements WalkingRoutePort {
        final AtomicInteger calls = new AtomicInteger();
        boolean enabled = true;
        boolean fail;
        boolean noRoute;
        Duration delay = Duration.ZERO;

        @Override
        public boolean enabled() {
            return enabled;
        }

        @Override
        public WalkingRouteResult walk(GeoPoint from, GeoPoint to) {
            calls.incrementAndGet();
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return WalkingRouteResult.failed();
            }
            if (fail) {
                return WalkingRouteResult.failed();
            }
            if (noRoute) {
                return WalkingRouteResult.noRoute();
            }
            GeoPoint mid = new GeoPoint((from.latitude() + to.latitude()) / 2 + 0.0001, (from.longitude() + to.longitude()) / 2);
            return WalkingRouteResult.found(new TravelLeg(StraightLineEstimator.minutes(from, to) * 2, 999, false, List.of(from, mid, to)));
        }
    }

    private final FakeWalking walking = new FakeWalking();

    private TravelTimeQueryService service(int maxCalls, Duration timeout) {
        WalkingRouteProperties properties = new WalkingRouteProperties(maxCalls, 4, timeout, null);
        return new TravelTimeQueryService(walking, new InMemoryTravelLegCacheAdapter(Clock.systemUTC(), properties), properties);
    }

    private TravelTimeQueryService service() {
        return service(60, Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("걸어갈 만한 쌍만 한 번씩 부르고(오가는 방향은 같은 값), 2km 넘는 쌍은 부르지 않고 어림값")
    void matrixWalksOnlyNearPairs() {
        TravelMatrixResult matrix = service().matrix(List.of(A, B, C, FAR), true);

        // 가까운 쌍: A-B, A-C, B-C = 3번. FAR와의 쌍(3개)은 부르지 않음
        assertThat(walking.calls).hasValue(3);
        assertThat(matrix.walkingAnswers()).isEqualTo(3);
        assertThat(matrix.minutes().get(0).get(1)).isEqualTo(StraightLineEstimator.minutes(A, B) * 2);
        assertThat(matrix.minutes().get(1).get(0)).isEqualTo(matrix.minutes().get(0).get(1));
        assertThat(matrix.minutes().get(0).get(3)).isEqualTo(StraightLineEstimator.minutes(A, FAR));
        assertThat(matrix.estimated()).as("2km 넘는 어림 구간이 섞임").isTrue();
    }

    @Test
    @DisplayName("모두 실제 도보면 estimated=false")
    void allWalked() {
        assertThat(service().matrix(List.of(A, B, C), true).estimated()).isFalse();
    }

    @Test
    @DisplayName("한 번 받은 쌍은 캐시에서 꺼내 다시 부르지 않는다 (표 → 구간, 반대 방향도)")
    void usesCache() {
        TravelTimeQueryService service = service();
        service.matrix(List.of(A, B, C), true);
        assertThat(walking.calls).hasValue(3);

        List<TravelLegResult> legs = service.legs(List.of(C, B, A));

        assertThat(walking.calls).hasValue(3);
        assertThat(legs).hasSize(2);
        assertThat(legs.get(0).path().get(0)).isEqualTo(C);
        assertThat(legs.get(0).path().get(legs.get(0).path().size() - 1)).isEqualTo(B);
        assertThat(legs.get(0).estimated()).isFalse();
    }

    @Test
    @DisplayName("한 번 계산에 부르는 수는 상한까지. 넘는 쌍은 어림값")
    void capsCalls() {
        TravelMatrixResult matrix = service(2, Duration.ofSeconds(5)).matrix(List.of(A, B, C), true);

        assertThat(walking.calls).hasValue(2);
        assertThat(matrix.estimated()).isTrue();
    }

    @Test
    @DisplayName("키가 없거나(꺼짐) 호출이 실패하면 어림값. 실패는 캐시하지 않아 다음에 다시 부름")
    void fallsBackToEstimate() {
        walking.enabled = false;
        TravelTimeQueryService service = service();
        assertThat(service.matrix(List.of(A, B), true).estimated()).isTrue();
        assertThat(service.walkingCallsNeeded(List.of(A, B))).as("꺼져 있으면 부를 것이 없음").isZero();
        assertThat(walking.calls).hasValue(0);

        walking.enabled = true;
        walking.fail = true;
        TravelMatrixResult failed = service.matrix(List.of(A, B), true);
        assertThat(failed.estimated()).isTrue();
        assertThat(failed.walkingAnswers()).as("실패는 답한 호출로 세지 않음").isZero();
        assertThat(failed.minutes().get(0).get(1)).isEqualTo(StraightLineEstimator.minutes(A, B));

        walking.fail = false;
        assertThat(service.matrix(List.of(A, B), true).estimated()).isFalse();
        assertThat(walking.calls).hasValue(2);
    }

    @Test
    @DisplayName("길이 없다는 답은 짧게 캐시해, 다시 계산해도 그 쌍을 부르지 않는다 (어림값)")
    void cachesNoRoute() {
        walking.noRoute = true;
        TravelTimeQueryService service = service();
        assertThat(service.matrix(List.of(A, B), true).walkingAnswers()).as("길 없음도 답한 호출").isEqualTo(1);

        assertThat(service.walkingCallsNeeded(List.of(A, B))).isZero();
        assertThat(service.matrix(List.of(A, B), true).estimated()).isTrue();
        assertThat(walking.calls).hasValue(1);
    }

    @Test
    @DisplayName("부르지 않기로 하면(회원 하루 제한) 캐시에 없는 쌍은 어림값. 구간(legs)은 언제나 부르지 않음")
    void noCallsWhenNotAllowed() {
        TravelTimeQueryService service = service();

        assertThat(service.walkingCallsNeeded(List.of(A, B, C))).isEqualTo(3);
        assertThat(service.matrix(List.of(A, B, C), false).estimated()).isTrue();
        assertThat(service.legs(List.of(A, B, C))).allSatisfy(leg -> assertThat(leg.estimated()).isTrue());
        assertThat(walking.calls).hasValue(0);
    }

    @Test
    @DisplayName("부를 쌍 수는 상한까지만 센다")
    void callsNeededCapped() {
        assertThat(service(2, Duration.ofSeconds(5)).walkingCallsNeeded(List.of(A, B, C))).isEqualTo(2);
    }

    @Test
    @DisplayName("정해진 시간 안에 답이 없으면 기다리지 않고 어림값")
    void timesOut() {
        walking.delay = Duration.ofSeconds(2);

        long started = System.nanoTime();
        TravelMatrixResult matrix = service(60, Duration.ofMillis(200)).matrix(List.of(A, B), true);

        assertThat(matrix.estimated()).isTrue();
        assertThat(Duration.ofNanos(System.nanoTime() - started)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("같은 좌표 · 장소 1곳 이하는 부르지 않는다")
    void trivial() {
        assertThat(service().legs(List.of(A))).isEmpty();
        assertThat(service().matrix(List.of(), true).minutes()).isEmpty();
        assertThat(service().matrix(List.of(A, A), true).estimated()).isTrue();
        assertThat(walking.calls).hasValue(0);
    }
}
