package com.pickong.route.application.service;

import com.pickong.common.domain.GeoPoint;
import com.pickong.route.application.dto.TravelLegResult;
import com.pickong.route.application.dto.TravelMatrixResult;
import com.pickong.route.application.port.in.TravelTimeQueryUseCase;
import com.pickong.route.application.port.out.TravelLegCachePort;
import com.pickong.route.application.port.out.WalkingRoutePort;
import com.pickong.route.application.port.out.WalkingRouteResult;
import com.pickong.route.domain.policy.StraightLineEstimator;
import com.pickong.route.domain.vo.TravelLeg;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/**
 * 이동 시간 표 · 구간 (#405, backend_blueprint 5.1.5). 장소 쌍마다:
 * <ol>
 *   <li>직선거리 × 1.3이 2km를 넘으면 대중교통을 가정한 어림값 (부르지 않음)</li>
 *   <li>캐시에 있으면 그 값 (걷는 길은 오가는 방향이 같다고 보고 한 쌍에 한 번. 길 없음도 짧게 캐시)</li>
 *   <li>없으면 외부 도보 길찾기(이동 시간 표를 부를 수 있게 허락받은 경우만). 한 번에 {@code maxCallsPerRequest}번까지, 동시에 {@code concurrency}개씩</li>
 *   <li>키가 없거나 · 실패 · 길 없음 · 상한 초과 · 시간 초과 · 부르지 않기로 했으면 어림값 (그 결과는 estimated)</li>
 * </ol>
 * 구간(legs)은 외부를 부르지 않습니다. 회원 하루 제한은 동선 추천(plan)이 세므로, 구간으로 제한을 우회하지 못하게 합니다.
 * DB를 쓰지 않아 트랜잭션이 없습니다. 부르는 쪽(plan)도 트랜잭션 밖에서 부릅니다.
 */
@Service
@EnableConfigurationProperties(WalkingRouteProperties.class)
public class TravelTimeQueryService implements TravelTimeQueryUseCase {

    private static final Logger log = LoggerFactory.getLogger(TravelTimeQueryService.class);

    private final WalkingRoutePort walking;
    private final TravelLegCachePort cache;
    private final WalkingRouteProperties properties;

    public TravelTimeQueryService(WalkingRoutePort walking, TravelLegCachePort cache, WalkingRouteProperties properties) {
        this.walking = walking;
        this.cache = cache;
        this.properties = properties;
    }

    @Override
    public int walkingCallsNeeded(List<GeoPoint> points) {
        if (!walking.enabled()) {
            return 0;
        }
        int needed = 0;
        for (GeoPoint[] pair : allPairs(points)) {
            if (walkable(pair[0], pair[1]) && cache.get(pair[0], pair[1]).isEmpty()) {
                needed++;
            }
        }
        return Math.min(needed, properties.maxCallsPerRequest());
    }

    @Override
    public TravelMatrixResult matrix(List<GeoPoint> points, boolean allowWalkingCalls) {
        int n = points.size();
        Resolved resolved = resolve(allPairs(points), allowWalkingCalls);
        List<TravelLeg> legs = resolved.legs();

        int[][] minutes = new int[n][n];
        boolean estimated = false;
        int k = 0;
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                TravelLeg leg = legs.get(k++);
                minutes[i][j] = leg.minutes();
                minutes[j][i] = leg.minutes();
                estimated |= leg.estimated();
            }
        }
        List<List<Integer>> rows = new ArrayList<>(n);
        for (int[] row : minutes) {
            rows.add(Arrays.stream(row).boxed().toList());
        }
        return new TravelMatrixResult(rows, estimated, resolved.answers());
    }

    @Override
    public List<TravelLegResult> legs(List<GeoPoint> points) {
        List<GeoPoint[]> pairs = new ArrayList<>();
        for (int i = 1; i < points.size(); i++) {
            pairs.add(new GeoPoint[] {points.get(i - 1), points.get(i)});
        }
        return resolve(pairs, false).legs().stream()
                .map(leg -> new TravelLegResult(leg.minutes(), leg.meters(), leg.estimated(), leg.path()))
                .toList();
    }

    /** i < j인 모든 쌍 (표의 위 절반) */
    private static List<GeoPoint[]> allPairs(List<GeoPoint> points) {
        List<GeoPoint[]> pairs = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            for (int j = i + 1; j < points.size(); j++) {
                pairs.add(new GeoPoint[] {points.get(i), points.get(j)});
            }
        }
        return pairs;
    }

    private static boolean walkable(GeoPoint from, GeoPoint to) {
        return !from.equals(to) && StraightLineEstimator.walkable(from, to);
    }

    /** 구한 구간들과, 외부 길찾기가 답한(FOUND · NO_ROUTE) 호출 수 */
    private record Resolved(List<TravelLeg> legs, int answers) {
    }

    /** 쌍마다 구간을 구합니다. 부를 수 있으면 캐시에 없는 걸어갈 만한 쌍만 외부 API를 (상한까지, 병렬로) 부릅니다 */
    private Resolved resolve(List<GeoPoint[]> pairs, boolean allowCalls) {
        TravelLeg[] result = new TravelLeg[pairs.size()];
        List<Integer> toCall = new ArrayList<>();
        boolean enabled = allowCalls && walking.enabled();
        for (int k = 0; k < pairs.size(); k++) {
            GeoPoint from = pairs.get(k)[0];
            GeoPoint to = pairs.get(k)[1];
            if (!walkable(from, to)) {
                result[k] = TravelLeg.estimate(from, to);
                continue;
            }
            Optional<TravelLeg> cached = cache.get(from, to);
            if (cached.isPresent()) {
                result[k] = cached.get();
            } else if (enabled && toCall.size() < properties.maxCallsPerRequest()) {
                toCall.add(k);
            } else {
                result[k] = TravelLeg.estimate(from, to);
            }
        }
        int answers = callAll(pairs, toCall, result);
        return new Resolved(List.of(result), answers);
    }

    /** @return 외부 길찾기가 답한(FOUND · NO_ROUTE) 호출 수 */
    private int callAll(List<GeoPoint[]> pairs, List<Integer> toCall, TravelLeg[] result) {
        if (toCall.isEmpty()) {
            return 0;
        }
        int answers = 0;
        Semaphore slots = new Semaphore(properties.concurrency());
        long deadline = System.nanoTime() + properties.timeout().toNanos();
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<WalkingRouteResult>> futures = new ArrayList<>(toCall.size());
            for (int k : toCall) {
                GeoPoint from = pairs.get(k)[0];
                GeoPoint to = pairs.get(k)[1];
                futures.add(executor.submit(() -> {
                    slots.acquire();
                    try {
                        return walking.walk(from, to);
                    } finally {
                        slots.release();
                    }
                }));
            }
            for (int i = 0; i < toCall.size(); i++) {
                int k = toCall.get(i);
                GeoPoint from = pairs.get(k)[0];
                GeoPoint to = pairs.get(k)[1];
                WalkingRouteResult walked = await(futures.get(i), deadline);
                TravelLeg estimate = TravelLeg.estimate(from, to);
                switch (walked.status()) {
                    case FOUND -> {
                        cache.put(from, to, walked.leg(), properties.cache().ttl());
                        result[k] = walked.leg();
                    }
                    case NO_ROUTE -> {
                        // 길이 없다는 답은 짧게 캐시해, 같은 일정을 다시 열어도 그 쌍을 또 부르지 않게 합니다.
                        cache.put(from, to, estimate, properties.cache().noRouteTtl());
                        result[k] = estimate;
                    }
                    case FAILED -> result[k] = estimate;
                }
                if (walked.status() != WalkingRouteResult.Status.FAILED) {
                    answers++;
                }
            }
            executor.shutdownNow();
        }
        return answers;
    }

    private static WalkingRouteResult await(Future<WalkingRouteResult> future, long deadline) {
        try {
            return future.get(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("도보 길찾기 시간 초과: 이 구간은 직선거리 어림값으로 채웁니다");
            return WalkingRouteResult.failed();
        } catch (ExecutionException e) {
            log.warn("도보 길찾기 실패: 이 구간은 직선거리 어림값으로 채웁니다", e.getCause());
            return WalkingRouteResult.failed();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return WalkingRouteResult.failed();
        }
    }
}
