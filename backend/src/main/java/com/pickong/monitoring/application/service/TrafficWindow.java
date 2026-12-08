package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.dto.SystemStatus;
import java.time.Instant;

/** 최근 24시간을 분 단위로 모음. 다시 시작하면 비움. p95는 구간 상한이라 실제보다 크거나 같음 */
final class TrafficWindow {

    static final int MINUTES = 24 * 60;
    static final long SLOW_MS = 1_000;
    /** 이 값 미만은 해당 구간. 마지막 이상은 열린 구간 */
    static final int[] UPPER_MS = {50, 100, 200, 500, 1_000, 2_000, 5_000, 10_000};

    private final Bucket[] buckets = new Bucket[MINUTES];

    synchronized void record(Instant at, int status, long durationMs) {
        long duration = Math.max(0, durationMs);
        long minute = at.getEpochSecond() / 60;
        int slot = (int) Math.floorMod(minute, MINUTES);
        Bucket bucket = buckets[slot];
        if (bucket == null || bucket.minute != minute) {
            bucket = new Bucket(minute);
            buckets[slot] = bucket;
        }
        bucket.count++;
        if (status >= 500) {
            bucket.errors++;
        }
        if (duration >= SLOW_MS) {
            bucket.slow++;
        }
        int bin = bin(duration);
        bucket.hist[bin]++;
        if (bin == UPPER_MS.length) {
            bucket.openMax = Math.max(bucket.openMax, duration);
        }
    }

    synchronized SystemStatus.Traffic snapshot(Instant now) {
        long minute = now.getEpochSecond() / 60;
        long oldest = minute - MINUTES + 1;
        long[] hist = new long[UPPER_MS.length + 1];
        long count = 0;
        long errors = 0;
        long slow = 0;
        long openMax = 0;
        for (Bucket bucket : buckets) {
            if (bucket == null || bucket.minute < oldest || bucket.minute > minute) {
                continue;
            }
            count += bucket.count;
            errors += bucket.errors;
            slow += bucket.slow;
            openMax = Math.max(openMax, bucket.openMax);
            for (int i = 0; i < hist.length; i++) {
                hist[i] += bucket.hist[i];
            }
        }
        return new SystemStatus.Traffic(count, errors, slow, p95(hist, count, openMax));
    }

    private static int bin(long durationMs) {
        for (int i = 0; i < UPPER_MS.length; i++) {
            if (durationMs < UPPER_MS[i]) {
                return i;
            }
        }
        return UPPER_MS.length;
    }

    private static long p95(long[] hist, long count, long openMax) {
        if (count == 0) {
            return 0;
        }
        long target = (count * 95 + 99) / 100;
        long seen = 0;
        for (int i = 0; i < hist.length; i++) {
            seen += hist[i];
            if (seen >= target) {
                return i == UPPER_MS.length ? Math.max(10_000, openMax) : UPPER_MS[i];
            }
        }
        return 0;
    }

    private static final class Bucket {
        private final long minute;
        private long count;
        private long errors;
        private long slow;
        private final long[] hist = new long[UPPER_MS.length + 1];
        private long openMax;

        private Bucket(long minute) {
            this.minute = minute;
        }
    }
}
