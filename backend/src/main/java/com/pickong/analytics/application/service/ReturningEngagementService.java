package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.ReturningEngagementReport;
import com.pickong.analytics.application.dto.ReturningEngagementReport.Status;
import com.pickong.analytics.application.port.in.ReturningEngagementUseCase;
import com.pickong.analytics.application.port.out.ReturningEngagementPort;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;

@Service
public class ReturningEngagementService implements ReturningEngagementUseCase {
    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final Duration CACHE_TTL = Duration.ofMinutes(15);
    private static final Duration RETRY_DELAY = Duration.ofMinutes(1);

    private final ReturningEngagementPort source;
    private final Clock clock;
    private ReturningEngagementReport cached;
    private Instant expiresAt;

    public ReturningEngagementService(ReturningEngagementPort source, Clock clock) {
        this.source = source;
        this.clock = clock;
    }

    // 여러 관리자가 동시에 열어도 이 서버에서는 한 번만 GA4에 요청합니다.
    @Override
    public synchronized ReturningEngagementReport report() {
        LocalDate to = LocalDate.now(clock.withZone(KOREA)).minusDays(1);
        if (cached != null && cached.to().equals(to) && clock.instant().isBefore(expiresAt)) {
            return cached;
        }
        cached = source.fetch(to.minusDays(29), to);
        expiresAt = clock.instant().plus(cached.status() == Status.UNAVAILABLE ? RETRY_DELAY : CACHE_TTL);
        return cached;
    }
}
