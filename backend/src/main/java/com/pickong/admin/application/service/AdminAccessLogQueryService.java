package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminAccessLogFilter;
import com.pickong.admin.application.dto.AdminAccessLogPage;
import com.pickong.admin.application.port.in.AdminAccessLogQueryUseCase;
import com.pickong.admin.application.port.out.AdminAccessLogPort;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.domain.vo.AdminAccessEvent;
import com.pickong.admin.domain.vo.AdminPermission;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class AdminAccessLogQueryService implements AdminAccessLogQueryUseCase {

    static final int PAGE_SIZE = 50;
    private static final int MAX_PAGE = 10_000;

    private final AdminAccountPort accounts;
    private final AdminAccessLogPort logs;
    private final Clock clock;

    public AdminAccessLogQueryService(AdminAccountPort accounts, AdminAccessLogPort logs, Clock clock) {
        this.accounts = accounts;
        this.logs = logs;
        this.clock = clock;
    }

    @Override
    public AdminAccessLogPage list(long actorId, AdminAccessLogFilter filter) {
        var actor = accounts.findActiveAccount(actorId).filter(account -> account.role().can(AdminPermission.VIEW_ACCESS_LOGS))
                .orElseThrow(() -> new BusinessException(CommonErrorCode.FORBIDDEN));
        if (filter.page() < 0 || filter.page() > MAX_PAGE
                || (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to()))
                || (filter.event() != null && Arrays.stream(AdminAccessEvent.values()).noneMatch(e -> e.name().equals(filter.event())))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        Long operatorViewer = actor.role() == AdminRole.SUPER_ADMIN ? null : actorId;
        List<AdminAccessLogPage.Item> items = logs.find(filter, operatorViewer, OffsetDateTime.now(clock), PAGE_SIZE + 1,
                (long) filter.page() * PAGE_SIZE);
        boolean hasNext = items.size() > PAGE_SIZE;
        return new AdminAccessLogPage(hasNext ? items.subList(0, PAGE_SIZE) : items, hasNext);
    }
}
