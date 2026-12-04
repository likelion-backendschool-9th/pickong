package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;

public interface AdminAuditLogQueryUseCase {

    /** 최고 관리자만 조회. 아니면 FORBIDDEN */
    AdminAuditLogPage list(long adminId, AdminAuditLogFilter filter);
}
