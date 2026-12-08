package com.pickong.monitoring.application.port.in;

import com.pickong.monitoring.application.dto.SystemStatus;
import java.time.Instant;
import java.util.List;

public interface JobRunUseCase {

    void plan(String name, Instant nextRunAt);

    void finish(String name, Instant now, boolean success, long durationMs, Instant nextRunAt);

    List<SystemStatus.Job> current(Instant now);
}
