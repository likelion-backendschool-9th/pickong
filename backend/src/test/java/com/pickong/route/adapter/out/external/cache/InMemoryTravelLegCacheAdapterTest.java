package com.pickong.route.adapter.out.external.cache;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.domain.vo.TravelLeg;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InMemoryTravelLegCacheAdapterTest {

    private static final GeoPoint A = new GeoPoint(37.5446, 127.0559);
    private static final GeoPoint M = new GeoPoint(37.5450, 127.0570);
    private static final GeoPoint B = new GeoPoint(37.5470, 127.0600);
    private static final TravelLeg A_TO_B = new TravelLeg(10, 754, false, List.of(A, M, B));

    private Instant now = Instant.parse("2026-12-04T06:00:00Z");
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    @Test
    @DisplayName("저장한 방향은 그대로, 반대 방향은 같은 시간 · 거리에 경로만 뒤집어 돌려준다")
    void bothDirections() {
        InMemoryTravelLegCacheAdapter cache = new InMemoryTravelLegCacheAdapter(clock, Duration.ofHours(24), 100);
        cache.put(A, B, A_TO_B);

        assertThat(cache.get(A, B)).contains(A_TO_B);
        assertThat(cache.get(B, A)).get().satisfies(leg -> {
            assertThat(leg.minutes()).isEqualTo(10);
            assertThat(leg.path()).containsExactly(B, M, A);
        });
    }

    @Test
    @DisplayName("반대 방향으로 저장해도 같은 칸 (한 쌍에 한 번)")
    void storedFromOtherSide() {
        InMemoryTravelLegCacheAdapter cache = new InMemoryTravelLegCacheAdapter(clock, Duration.ofHours(24), 100);
        cache.put(B, A, A_TO_B.reversed());

        assertThat(cache.get(A, B)).get().extracting(TravelLeg::path).isEqualTo(List.of(A, M, B));
    }

    @Test
    @DisplayName("소수 6자리(약 10cm) 안의 차이는 같은 장소로 본다")
    void roundsCoordinates() {
        InMemoryTravelLegCacheAdapter cache = new InMemoryTravelLegCacheAdapter(clock, Duration.ofHours(24), 100);
        cache.put(A, B, A_TO_B);

        assertThat(cache.get(new GeoPoint(37.54460000001, 127.0559), B)).isPresent();
        assertThat(cache.get(new GeoPoint(37.5447, 127.0559), B)).isEmpty();
    }

    @Test
    @DisplayName("기한(기본 하루)이 지나면 버려 최신 길을 다시 받게 한다")
    void expires() {
        InMemoryTravelLegCacheAdapter cache = new InMemoryTravelLegCacheAdapter(clock, Duration.ofHours(24), 100);
        cache.put(A, B, A_TO_B);

        now = now.plus(Duration.ofHours(24)).minusSeconds(1);
        assertThat(cache.get(A, B)).isPresent();
        now = now.plusSeconds(1);
        assertThat(cache.get(A, B)).isEmpty();
    }

    @Test
    @DisplayName("칸이 다 차면 만료된 것부터 지우고, 그래도 차 있으면 비운 뒤 새 값을 넣는다")
    void evicts() {
        InMemoryTravelLegCacheAdapter cache = new InMemoryTravelLegCacheAdapter(clock, Duration.ofHours(24), 2);
        GeoPoint c = new GeoPoint(37.55, 127.06);
        GeoPoint d = new GeoPoint(37.56, 127.07);
        cache.put(A, B, A_TO_B);
        cache.put(A, c, TravelLeg.estimate(A, c));

        cache.put(A, d, TravelLeg.estimate(A, d));

        assertThat(cache.get(A, d)).isPresent();
        assertThat(cache.get(A, B)).isEmpty();
    }
}
