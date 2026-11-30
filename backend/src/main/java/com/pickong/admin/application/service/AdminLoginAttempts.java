package com.pickong.admin.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.function.LongSupplier;

final class AdminLoginAttempts {
    private static final long WINDOW = Duration.ofMinutes(1).toNanos();
    private static final int PER_PEER = 120;
    private static final int PER_ACCOUNT = 10;
    private static final int MAX_PEERS = 1024;
    private static final int MAX_ACCOUNTS = 4096;

    private final LongSupplier nanoTime;
    private final LinkedHashMap<String, Window> peers = new LinkedHashMap<>(16, 0.75f, true);
    private final LinkedHashMap<String, Window> accounts = new LinkedHashMap<>(16, 0.75f, true);

    AdminLoginAttempts(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    synchronized void acquire(String peer, String username) {
        long now = nanoTime.getAsLong();
        String account = username.toLowerCase(Locale.ROOT);
        if (!consume(peers, peer, PER_PEER, MAX_PEERS, now)
                || !consume(accounts, account, PER_ACCOUNT, MAX_ACCOUNTS, now)) {
            throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS);
        }
    }

    private static boolean consume(LinkedHashMap<String, Window> buckets, String key, int limit, int capacity, long now) {
        buckets.values().removeIf(window -> now - window.started() >= WINDOW);
        Window window = buckets.get(key);
        if (window != null && window.count() == limit) {
            return false;
        }
        if (window == null && buckets.size() == capacity) {
            buckets.pollFirstEntry();
        }
        buckets.put(key, window == null ? new Window(now, 1) : new Window(window.started(), window.count() + 1));
        return true;
    }

    private record Window(long started, int count) { }
}
