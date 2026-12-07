package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.dto.SystemStatus;
import com.pickong.monitoring.application.dto.SystemStatus.Job;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** 이 프로세스에서 돈 정기 작업. 다시 시작하면 비움 */
final class JobRuns {

    private final ConcurrentMap<String, State> states = new ConcurrentHashMap<>();

    void plan(String name, Instant nextRunAt) {
        State state = states.computeIfAbsent(name, key -> new State());
        synchronized (state) {
            state.nextRunAt = nextRunAt;
        }
    }

    void finish(String name, Instant now, boolean success, long durationMs, Instant nextRunAt) {
        State state = states.computeIfAbsent(name, key -> new State());
        synchronized (state) {
            state.lastRunAt = now;
            state.lastResult = success ? Job.Result.SUCCESS : Job.Result.FAILED;
            state.lastDurationMs = Math.max(0, durationMs);
            state.nextRunAt = nextRunAt;
            if (!success) {
                state.failures.add(now);
            }
        }
    }

    List<Job> snapshot(Instant now) {
        Instant cutoff = now.minus(Duration.ofHours(24));
        List<Job> jobs = new ArrayList<>();
        for (var entry : states.entrySet()) {
            State state = entry.getValue();
            synchronized (state) {
                state.failures.removeIf(at -> !at.isAfter(cutoff));
                jobs.add(new Job(entry.getKey(), state.lastRunAt, state.lastResult, state.lastDurationMs,
                        state.nextRunAt, state.failures.size()));
            }
        }
        jobs.sort(Comparator.comparing(Job::name));
        return List.copyOf(jobs);
    }

    private static final class State {
        private Instant lastRunAt;
        private Job.Result lastResult;
        private Long lastDurationMs;
        private Instant nextRunAt;
        private final List<Instant> failures = new ArrayList<>();
    }
}
