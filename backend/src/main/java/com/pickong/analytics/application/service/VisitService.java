package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.ServiceStats;
import com.pickong.analytics.application.port.in.ServiceStatsQueryUseCase;
import com.pickong.analytics.application.port.in.VisitUseCase;
import com.pickong.analytics.application.port.out.ServiceStatsQueryPort;
import com.pickong.analytics.application.port.out.VisitPort;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class VisitService implements VisitUseCase, ServiceStatsQueryUseCase {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final int CHART_DAYS = 14;
    private static final int SOURCE_MAX = 100;

    private final VisitPort visits;
    private final ServiceStatsQueryPort stats;
    private final Clock clock;
    private final int retentionDays;

    public VisitService(VisitPort visits, ServiceStatsQueryPort stats, Clock clock,
            @Value("${pickong.analytics.visit-retention-days:400}") int retentionDays) {
        this.visits = visits;
        this.stats = stats;
        this.clock = clock;
        this.retentionDays = retentionDays;
    }

    @Override
    public void record(UUID visitorId, Long userId, String source) {
        visits.insertIfAbsent(today(), visitorId, userId, normalize(source));
    }

    @Override
    public void anonymize(long userId) {
        visits.anonymize(userId);
    }

    @Override
    public int purgeExpired() {
        return visits.deleteBefore(today().minusDays(retentionDays));
    }

    @Override
    @Transactional(readOnly = true)
    public ServiceStats getStats() {
        LocalDate today = today();
        return stats.find(today.minusDays(CHART_DAYS - 1), today);
    }

    private LocalDate today() {
        return LocalDate.ofInstant(clock.instant(), KOREA);
    }

    // 출처는 통계용 이름만 남김. 주소 전체나 검색어처럼 보이는 값은 버림
    private static String normalize(String source) {
        if (source == null) {
            return null;
        }
        String value = source.strip().toLowerCase(Locale.ROOT);
        return value.length() <= SOURCE_MAX && value.matches("[a-z0-9가-힣._-]+") ? value : null;
    }
}
