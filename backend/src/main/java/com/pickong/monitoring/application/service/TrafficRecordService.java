package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.dto.SystemStatus;
import com.pickong.monitoring.application.port.in.TrafficRecordUseCase;
import java.time.Instant;
import org.springframework.stereotype.Service;

@Service
public class TrafficRecordService implements TrafficRecordUseCase {

    private final TrafficWindow window = new TrafficWindow();

    @Override
    public void record(Instant at, int status, long durationMs) {
        window.record(at, status, durationMs);
    }

    @Override
    public SystemStatus.Traffic last24h(Instant now) {
        return window.snapshot(now);
    }
}
