package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.port.in.AdminAuditLogQueryUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.application.port.out.AdminAuditLogQueryPort;
import com.pickong.admin.domain.vo.AdminPermission;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminAuditLogService implements AdminAuditLogQueryUseCase {

    static final int PAGE_SIZE = 50;
    private static final int MAX_PAGE = 10_000;

    private final AdminAccountPort accounts;
    private final AdminAuditLogQueryPort logs;

    public AdminAuditLogService(AdminAccountPort accounts, AdminAuditLogQueryPort logs) {
        this.accounts = accounts;
        this.logs = logs;
    }

    @Override
    public AdminAuditLogPage list(long adminId, AdminAuditLogFilter filter) {
        boolean superAdmin = accounts.findActiveAccount(adminId)
                .map(account -> account.role().can(AdminPermission.VIEW_AUDIT_LOGS)).orElse(false);
        if (!superAdmin) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        if (filter.page() < 0 || filter.page() > MAX_PAGE
                || (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to()))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        // 다음 쪽이 있는지 알기 위해 하나 더 읽음
        List<AdminAuditLogPage.Item> items = logs.find(filter, PAGE_SIZE + 1, (long) filter.page() * PAGE_SIZE);
        boolean hasNext = items.size() > PAGE_SIZE;
        return new AdminAuditLogPage(hasNext ? items.subList(0, PAGE_SIZE) : items, hasNext);
    }
}
