package com.pickong.monitoring.application.port.in;

import com.pickong.monitoring.application.dto.SystemStatus;
import java.time.Instant;

public interface TrafficRecordUseCase {

    void record(Instant at, int status, long durationMs);

    SystemStatus.Traffic last24h(Instant now);
}
