package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.AdminExplore;
import com.pickong.analytics.application.port.in.AdminExploreQueryUseCase;
import com.pickong.analytics.application.port.out.AdminExploreQueryPort;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminExploreService implements AdminExploreQueryUseCase {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final Set<Integer> PERIODS = Set.of(7, 30, 90);
    private static final int ACTIVITY_LIMIT = 12;

    private final AdminExploreQueryPort explore;
    private final Clock clock;

    public AdminExploreService(AdminExploreQueryPort explore, Clock clock) {
        this.explore = explore;
        this.clock = clock;
    }

    @Override
    public List<AdminExplore.Region> regions() {
        return explore.regions();
    }

    @Override
    public List<AdminExplore.Shape> regionShapes() {
        return explore.regionShapes();
    }

    @Override
    public List<AdminExplore.Event> recentActivity() {
        return explore.recentActivity(ACTIVITY_LIMIT);
    }

    @Override
    public AdminExplore.Heatmap heatmap(int days) {
        if (!PERIODS.contains(days)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        LocalDate from = LocalDate.ofInstant(clock.instant(), KOREA).minusDays(days - 1L);
        return new AdminExplore.Heatmap(days, explore.activityByHour(from.atStartOfDay(KOREA).toOffsetDateTime()));
    }
}
