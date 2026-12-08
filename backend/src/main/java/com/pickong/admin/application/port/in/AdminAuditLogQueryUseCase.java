package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;

public interface AdminAuditLogQueryUseCase {

    /** 최고 관리자만 조회. 아니면 FORBIDDEN */
    AdminAuditLogPage list(long adminId, AdminAuditLogFilter filter);

    /** 감사 로그 CSV 내보내기 요청을 기록합니다. 호출자 ID는 인증 정보에서 읽습니다. */
    void recordCsvExport(long adminId, AdminAuditLogFilter filter, int rowCount, boolean truncated);
}
