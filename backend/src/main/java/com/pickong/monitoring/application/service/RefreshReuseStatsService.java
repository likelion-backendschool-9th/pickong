package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.dto.SystemStatus.RefreshReuse;
import com.pickong.monitoring.application.dto.SystemStatus.RefreshReuse.BucketCount;
import com.pickong.monitoring.application.dto.SystemStatus.RefreshReuse.ReasonCount;
import com.pickong.monitoring.application.port.in.RefreshReuseStatsUseCase;
import com.pickong.monitoring.application.port.out.RefreshReuseStore;
import com.pickong.monitoring.domain.ElapsedBucket;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@EnableConfigurationProperties(RefreshReuseProperties.class)
public class RefreshReuseStatsService implements RefreshReuseStatsUseCase {

    static final String GRACE_RETRY = "GRACE_RETRY";
    static final String REVOKED = "REVOKED";
    /** 운영 상태 화면에 보여 줄 기간(오늘 포함) */
    static final int DAYS = 7;

    private final RefreshReuseStore store;
    private final RefreshReuseProperties properties;
    private final Clock clock;

    public RefreshReuseStatsService(RefreshReuseStore store, RefreshReuseProperties properties, Clock clock) {
        this.store = store;
        this.properties = properties;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void record(String outcome, String reason, long sinceRevokedSeconds, Instant occurredAt) {
        store.increment(LocalDate.ofInstant(occurredAt, ApiUsageService.KOREA), outcome, reason,
                ElapsedBucket.of(sinceRevokedSeconds).name());
    }

    /**
     * 최근 7일 합계. 세션 폐기는 원인별로, 경과 시간은 모든 구간을 순서대로(없으면 0) 돌려줍니다.
     * 유예 재발급의 원인(유예 안 재시도 · 동시 요청)은 나누지 않고 합칩니다.
     */
    @Override
    @Transactional(readOnly = true)
    public RefreshReuse lastWeek(Instant now) {
        LocalDate from = LocalDate.ofInstant(now, ApiUsageService.KOREA).minusDays(DAYS - 1);
        long graceRetries = 0;
        long revoked = 0;
        Map<String, Long> byReason = new TreeMap<>();
        Map<ElapsedBucket, long[]> byBucket = new EnumMap<>(ElapsedBucket.class);
        for (ElapsedBucket bucket : ElapsedBucket.values()) {
            byBucket.put(bucket, new long[2]);
        }
        for (RefreshReuseStore.Row row : store.countsSince(from)) {
            long[] bucket = byBucket.get(bucketOf(row.elapsedBucket()));
            if (GRACE_RETRY.equals(row.outcome())) {
                graceRetries += row.count();
                bucket[0] += row.count();
            } else if (REVOKED.equals(row.outcome())) {
                revoked += row.count();
                bucket[1] += row.count();
                byReason.merge(row.reason(), row.count(), Long::sum);
            }
        }
        List<ReasonCount> reasons = new ArrayList<>();
        byReason.forEach((reason, count) -> reasons.add(new ReasonCount(reason, count)));
        List<BucketCount> buckets = new ArrayList<>();
        byBucket.forEach((bucket, counts) -> buckets.add(new BucketCount(bucket.name(), counts[0], counts[1])));
        return new RefreshReuse(DAYS, graceRetries, revoked, reasons, buckets);
    }

    /** 저장된 구간 이름이 바뀌었으면 마지막 구간으로 셉니다(화면에서 빠지지 않게). */
    private static ElapsedBucket bucketOf(String name) {
        try {
            return ElapsedBucket.valueOf(name);
        } catch (IllegalArgumentException e) {
            return ElapsedBucket.OVER_1D;
        }
    }

    @Override
    @Transactional
    public int deleteExpired() {
        LocalDate today = LocalDate.ofInstant(clock.instant(), ApiUsageService.KOREA);
        return store.deleteBefore(today.minusDays(properties.retention().toDays()));
    }
}
