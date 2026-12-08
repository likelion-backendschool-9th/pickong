package com.pickong.monitoring.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminUsageAccessUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.monitoring.application.dto.ApiUsageView;
import com.pickong.monitoring.application.dto.ApiUsageView.ApiItem;
import com.pickong.monitoring.application.port.in.ApiUsageUseCase;
import com.pickong.monitoring.application.port.out.AlertPort;
import com.pickong.monitoring.application.port.out.ApiUsageStore;
import com.pickong.monitoring.application.port.out.ApiUsageStore.Policy;
import com.pickong.monitoring.domain.MonitoringErrorCode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApiUsageService implements ApiUsageUseCase {
    static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final String LIMIT_CHANGE = "ADMIN_API_USAGE_LIMIT_CHANGE";

    private final ApiUsageStore store;
    private final AlertPort alerts;
    private final AdminUsageAccessUseCase admins;
    private final AdminActionLogUseCase actionLogs;
    private final Clock clock;

    public ApiUsageService(ApiUsageStore store, AlertPort alerts, AdminUsageAccessUseCase admins,
            AdminActionLogUseCase actionLogs, Clock clock) {
        this.store = store;
        this.alerts = alerts;
        this.admins = admins;
        this.actionLogs = actionLogs;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ApiUsageView list(long adminId) {
        if (!admins.isActive(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        var now = OffsetDateTime.now(clock.withZone(KOREA));
        return new ApiUsageView(now, alerts.isConfigured(),
                store.policies().stream().map(policy -> item(policy, now.toLocalDate())).toList());
    }

    @Override
    @Transactional
    public ApiItem updateLimit(long adminId, String apiId, Integer monthlyLimit, boolean blockOnLimit) {
        if (!admins.lockSuperAdminAccess(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        if (monthlyLimit != null && (monthlyLimit < 1 || monthlyLimit > 10_000_000) || (blockOnLimit && monthlyLimit == null)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        Policy current = store.lockPolicy(apiId).orElseThrow(() -> new BusinessException(MonitoringErrorCode.API_USAGE_NOT_FOUND));
        var now = OffsetDateTime.now(clock.withZone(KOREA));
        Policy updated = new Policy(apiId, current.name(), current.purpose(), monthlyLimit, blockOnLimit);
        store.updatePolicy(updated, now);
        actionLogs.record(new AdminActionLogEntry(adminId, LIMIT_CHANGE, null, null, null,
                "api=" + apiId + ";monthlyLimit=" + current.monthlyLimit() + "->" + monthlyLimit
                        + ";blockOnLimit=" + current.blockOnLimit() + "->" + blockOnLimit,
                null, now));
        ApiItem result = item(updated, now.toLocalDate());
        store.enqueueAlerts(updated, result.yearMonth(), result.month(), now);
        return result;
    }

    private ApiItem item(Policy policy, LocalDate today) {
        String month = YearMonth.from(today).toString();
        var counts = store.monthlyCounts(policy.apiId(), month);
        var daily = store.dailyCounts(policy.apiId(), today);
        int todayCount = daily.getLast().count();
        Integer limit = policy.monthlyLimit();
        Integer percent = limit == null ? null : (int) Math.min(Integer.MAX_VALUE, (long) counts.calls() * 100 / limit);
        boolean warning = percent != null && percent >= 80;
        boolean reached = percent != null && percent >= 100;
        boolean blocked = policy.blockOnLimit() && reached;
        return new ApiItem(policy.apiId(), policy.name(), policy.purpose(), todayCount, counts.calls(), counts.failures(),
                limit, policy.blockOnLimit(), blocked, daily, store.sentAlerts(policy.apiId(), month), month, percent, warning, reached);
    }
}
