package com.pickong.admin.application.port.out;

import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import java.util.List;

public interface AdminAuditLogQueryPort {

    /** 최신순으로 limit개까지 */
    List<AdminAuditLogPage.Item> find(AdminAuditLogFilter filter, int limit, long offset);
}
