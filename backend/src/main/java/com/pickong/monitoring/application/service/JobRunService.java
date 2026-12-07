package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.dto.SystemStatus;
import com.pickong.monitoring.application.port.in.JobRunUseCase;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class JobRunService implements JobRunUseCase {

    private final JobRuns runs = new JobRuns();

    @Override
    public void plan(String name, Instant nextRunAt) {
        runs.plan(name, nextRunAt);
    }

    @Override
    public void finish(String name, Instant now, boolean success, long durationMs, Instant nextRunAt) {
        runs.finish(name, now, success, durationMs, nextRunAt);
    }

    @Override
    public List<SystemStatus.Job> current(Instant now) {
        return runs.snapshot(now);
    }
}
