package com.pickong.monitoring.application.service;

import com.pickong.monitoring.application.dto.ComponentStatus;
import com.pickong.monitoring.application.dto.SystemStatus;
import com.pickong.monitoring.application.port.in.JobRunUseCase;
import com.pickong.monitoring.application.port.in.RefreshReuseStatsUseCase;
import com.pickong.monitoring.application.port.in.SystemStatusUseCase;
import com.pickong.monitoring.application.port.in.TrafficRecordUseCase;
import com.pickong.monitoring.application.port.out.AlertPort;
import com.pickong.monitoring.application.port.out.AppInfoPort;
import com.pickong.monitoring.application.port.out.HealthProbePort;
import java.io.File;
import java.lang.management.ManagementFactory;
import java.time.Clock;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class SystemStatusService implements SystemStatusUseCase {

    /** 잠깐 끊긴 것으로 알리지 않도록 연속으로 이만큼 실패해야 장애 */
    private static final int FAILURES_TO_ALERT = 2;
    private static final long MB = 1024 * 1024;
    private static final long GB = 1024 * MB;

    private final HealthProbePort health;
    private final AlertPort alerts;
    private final Clock clock;
    private final AppInfoPort app;
    private final TrafficRecordUseCase traffic;
    private final JobRunUseCase jobs;
    private final RefreshReuseStatsUseCase refreshReuse;
    private final Map<String, Integer> failures = new HashMap<>();
    private final Set<String> alerted = new HashSet<>();

    public SystemStatusService(HealthProbePort health, AlertPort alerts, Clock clock, AppInfoPort app,
            TrafficRecordUseCase traffic, JobRunUseCase jobs, RefreshReuseStatsUseCase refreshReuse) {
        this.health = health;
        this.alerts = alerts;
        this.clock = clock;
        this.app = app;
        this.traffic = traffic;
        this.jobs = jobs;
        this.refreshReuse = refreshReuse;
    }

    @Override
    public SystemStatus getStatus() {
        Instant now = clock.instant();
        Runtime runtime = Runtime.getRuntime();
        File disk = new File(".").getAbsoluteFile();
        long[] runs = runsOrZero();
        return new SystemStatus(now, health.probe(),
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000,
                (runtime.totalMemory() - runtime.freeMemory()) / MB, runtime.maxMemory() / MB,
                disk.getUsableSpace() / GB, disk.getTotalSpace() / GB,
                runs[0], runs[1], alerts.isConfigured(),
                app.current(), traffic.last24h(now), jobs.current(now), refreshReuseOrNull(now));
    }

    // 집계를 못 읽어도 상태 화면은 떠야 함. null이면 화면이 그 칸을 그리지 않음
    private SystemStatus.RefreshReuse refreshReuseOrNull(Instant now) {
        try {
            return refreshReuse.lastWeek(now);
        } catch (RuntimeException e) {
            return null;
        }
    }

    // DB가 죽었을 때도 상태 화면은 떠야 함
    private long[] runsOrZero() {
        try {
            return health.importRunsLast24h();
        } catch (RuntimeException e) {
            return new long[] {0, 0};
        }
    }

    @Override
    public synchronized void checkAndAlert() {
        if (!alerts.isConfigured()) {
            return;
        }
        List<ComponentStatus> components = health.probe();
        for (ComponentStatus component : components) {
            String name = component.name();
            if (component.state() == ComponentStatus.State.DOWN) {
                int count = failures.merge(name, 1, Integer::sum);
                if (count >= FAILURES_TO_ALERT && !alerted.contains(name) && alerts.send("🔴 [찜콩] " + name + " 연결 실패")) {
                    alerted.add(name);
                }
            } else {
                failures.remove(name);
                if (alerted.contains(name) && alerts.send("🟢 [찜콩] " + name + " 정상화")) {
                    alerted.remove(name);
                }
            }
        }
    }
}
