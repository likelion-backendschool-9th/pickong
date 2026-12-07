package com.pickong.admin.application.port.in;

public interface AdminFinancialAccessUseCase {
    boolean isActive(long adminId);

    /** 활성 SUPER_ADMIN. 매출 조회와 CSV 다운로드에 씁니다. */
    boolean isActiveSuperAdmin(long adminId);

    boolean lockFinancialWriteAccess(long adminId);
}
