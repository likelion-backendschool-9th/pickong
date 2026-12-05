package com.pickong.route.adapter.out.external.cache;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.port.out.TravelLegCachePort;
import com.pickong.route.application.service.WalkingRouteProperties;
import com.pickong.route.domain.vo.TravelLeg;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 길찾기 결과 메모리 캐시. 기한(찾은 길은 기본 하루, 길 없음은 1시간)이 지나면 버려 최신 길을 다시 받습니다(카카오 운영정책 제5조 20호).
 * 칸이 다 차면 오래 안 쓴 것부터 지웁니다(LRU). 서버 한 대 기준이며 여러 대가 되면 공유 캐시로 바꿉니다.
 * 좌표는 소수 6자리(약 10cm)로 맞춰 같은 장소를 같은 칸에 둡니다.
 */
@Component
public class InMemoryTravelLegCacheAdapter implements TravelLegCachePort {

    private final Clock clock;
    private final Map<Key, Entry> entries;

    public InMemoryTravelLegCacheAdapter(Clock clock, WalkingRouteProperties properties) {
        this.clock = clock;
        int maxEntries = properties.cache().maxEntries();
        // accessOrder=true: 꺼낼 때마다 맨 뒤로 옮겨, 넘치면 맨 앞(가장 오래 안 쓴 것)을 지웁니다.
        this.entries = new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<Key, Entry> eldest) {
                return size() > maxEntries;
            }
        };
    }

    @Override
    public synchronized Optional<TravelLeg> get(GeoPoint from, GeoPoint to) {
        Key key = Key.of(from, to);
        Entry entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (!entry.expiresAt().isAfter(clock.instant())) {
            entries.remove(key);
            return Optional.empty();
        }
        return Optional.of(key.forward(from) ? entry.leg() : entry.leg().reversed());
    }

    @Override
    public synchronized void put(GeoPoint from, GeoPoint to, TravelLeg leg, Duration ttl) {
        Key key = Key.of(from, to);
        entries.put(key, new Entry(key.forward(from) ? leg : leg.reversed(), clock.instant().plus(ttl)));
    }

    /** 두 좌표를 정해진 순서(작은 쪽 먼저)로 둔 열쇠 */
    record Key(long aLat, long aLng, long bLat, long bLng) {

        static Key of(GeoPoint p, GeoPoint q) {
            long[] a = scaled(p);
            long[] b = scaled(q);
            boolean pFirst = a[0] < b[0] || (a[0] == b[0] && a[1] <= b[1]);
            return pFirst ? new Key(a[0], a[1], b[0], b[1]) : new Key(b[0], b[1], a[0], a[1]);
        }

        /** 저장한 방향(작은 쪽 → 큰 쪽)과 같은 방향으로 묻는지 */
        boolean forward(GeoPoint from) {
            long[] f = scaled(from);
            return f[0] == aLat && f[1] == aLng;
        }

        private static long[] scaled(GeoPoint p) {
            return new long[] {Math.round(p.latitude() * 1_000_000), Math.round(p.longitude() * 1_000_000)};
        }
    }

    private record Entry(TravelLeg leg, Instant expiresAt) {
    }
}
