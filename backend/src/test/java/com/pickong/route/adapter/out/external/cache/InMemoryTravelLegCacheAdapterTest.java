package com.pickong.route.adapter.out.external.cache;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.service.WalkingRouteProperties;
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
    private static final Duration DAY = Duration.ofHours(24);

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
        InMemoryTravelLegCacheAdapter cache = cache(100);
        cache.put(A, B, A_TO_B, DAY);

        assertThat(cache.get(A, B)).contains(A_TO_B);
        assertThat(cache.get(B, A)).get().satisfies(leg -> {
            assertThat(leg.minutes()).isEqualTo(10);
            assertThat(leg.path()).containsExactly(B, M, A);
        });
    }

    @Test
    @DisplayName("반대 방향으로 저장해도 같은 칸 (한 쌍에 한 번)")
    void storedFromOtherSide() {
        InMemoryTravelLegCacheAdapter cache = cache(100);
        cache.put(B, A, A_TO_B.reversed(), DAY);

        assertThat(cache.get(A, B)).get().extracting(TravelLeg::path).isEqualTo(List.of(A, M, B));
    }

    @Test
    @DisplayName("소수 6자리(약 10cm) 안의 차이는 같은 장소로 본다")
    void roundsCoordinates() {
        InMemoryTravelLegCacheAdapter cache = cache(100);
        cache.put(A, B, A_TO_B, DAY);

        assertThat(cache.get(new GeoPoint(37.54460000001, 127.0559), B)).isPresent();
        assertThat(cache.get(new GeoPoint(37.5447, 127.0559), B)).isEmpty();
    }

    @Test
    @DisplayName("넣을 때 정한 기한이 지나면 버린다 (찾은 길은 하루, 길 없음은 1시간처럼 따로)")
    void expires() {
        InMemoryTravelLegCacheAdapter cache = cache(100);
        GeoPoint c = new GeoPoint(37.55, 127.06);
        cache.put(A, B, A_TO_B, DAY);
        cache.put(A, c, TravelLeg.estimate(A, c), Duration.ofHours(1));

        now = now.plus(Duration.ofHours(1));
        assertThat(cache.get(A, c)).as("1시간 기한").isEmpty();
        assertThat(cache.get(A, B)).isPresent();
        now = now.plus(Duration.ofHours(23));
        assertThat(cache.get(A, B)).as("하루 기한").isEmpty();
    }

    @Test
    @DisplayName("칸이 다 차면 오래 안 쓴 것부터 지운다 (꺼내 쓴 칸은 남음, 전부 비우지 않음)")
    void evictsLeastRecentlyUsed() {
        InMemoryTravelLegCacheAdapter cache = cache(2);
        GeoPoint c = new GeoPoint(37.55, 127.06);
        GeoPoint d = new GeoPoint(37.56, 127.07);
        cache.put(A, B, A_TO_B, DAY);
        cache.put(A, c, TravelLeg.estimate(A, c), DAY);
        cache.get(A, B); // A-B를 최근에 씀 → A-c가 가장 오래 안 씀

        cache.put(A, d, TravelLeg.estimate(A, d), DAY);

        assertThat(cache.get(A, d)).isPresent();
        assertThat(cache.get(A, B)).isPresent();
        assertThat(cache.get(A, c)).isEmpty();
    }

    private InMemoryTravelLegCacheAdapter cache(int maxEntries) {
        return new InMemoryTravelLegCacheAdapter(clock,
                new WalkingRouteProperties(null, null, null, new WalkingRouteProperties.Cache(null, null, maxEntries)));
    }
}
