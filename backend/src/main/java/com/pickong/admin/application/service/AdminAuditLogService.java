package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminAuditLogQueryUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.application.port.out.AdminAuditLogQueryPort;
import com.pickong.admin.domain.vo.AdminPermission;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminAuditLogService implements AdminAuditLogQueryUseCase {

    static final int PAGE_SIZE = 50;
    private static final int MAX_PAGE = 10_000;
    static final String CSV_EXPORT = "ADMIN_AUDIT_LOG_CSV_EXPORT";
    private static final int MAX_ROWS = 10_000;

    private final AdminAccountPort accounts;
    private final AdminAuditLogQueryPort logs;
    private final AdminActionLogUseCase actions;
    private final Clock clock;

    public AdminAuditLogService(AdminAccountPort accounts, AdminAuditLogQueryPort logs, AdminActionLogUseCase actions, Clock clock) {
        this.accounts = accounts;
        this.logs = logs;
        this.actions = actions;
        this.clock = clock;
    }

    @Override
    public AdminAuditLogPage list(long adminId, AdminAuditLogFilter filter) {
        requireSuperAdmin(adminId);
        if (filter.page() < 0 || filter.page() > MAX_PAGE
                || (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to()))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        // 다음 쪽이 있는지 알기 위해 하나 더 읽음
        List<AdminAuditLogPage.Item> items = logs.find(filter, PAGE_SIZE + 1, (long) filter.page() * PAGE_SIZE);
        boolean hasNext = items.size() > PAGE_SIZE;
        return new AdminAuditLogPage(hasNext ? items.subList(0, PAGE_SIZE) : items, hasNext);
    }

    /** 브라우저에서 CSV를 만들기 전에 내보내기 요청을 기록합니다. */
    @Override
    @Transactional
    public void recordCsvExport(long adminId, AdminAuditLogFilter filter, int rowCount, boolean truncated) {
        requireSuperAdmin(adminId);
        if (rowCount < 0 || rowCount > MAX_ROWS
                || (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to()))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        actions.record(new AdminActionLogEntry(adminId, CSV_EXPORT, null, null, null, detail(filter, rowCount, truncated),
                null, OffsetDateTime.now(clock)));
    }

    private void requireSuperAdmin(long adminId) {
        boolean superAdmin = accounts.findActiveAccount(adminId)
                .map(account -> account.role().can(AdminPermission.VIEW_AUDIT_LOGS)).orElse(false);
        if (!superAdmin) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    private String detail(AdminAuditLogFilter filter, int rowCount, boolean truncated) {
        StringBuilder text = new StringBuilder("rows=").append(rowCount).append(";truncated=").append(truncated);
        if (filter.actionType() != null) {
            if (filter.actionType().matches("[A-Z][A-Z0-9_]{0,59}")) {
                text.append(";action=").append(filter.actionType());
            } else {
                text.append(";actionFilter=true");
            }
        }
        if (filter.adminUsername() != null) {
            var account = accounts.findCredentials(filter.adminUsername()).map(AdminAccountPort.Credentials::account);
            if (account.isPresent()) {
                text.append(";adminFilterId=").append(account.get().id());
            } else {
                text.append(";adminFilterUnmatched=true");
            }
        }
        if (filter.from() != null) {
            text.append(";from=").append(filter.from());
        }
        if (filter.to() != null) {
            text.append(";to=").append(filter.to());
        }
        return text.toString();
    }

}
