package com.pickong.admin.application.port.in;

public interface AdminUsageAccessUseCase {
    boolean isActive(long adminId);

    /** 호출자의 트랜잭션에 관리자 역할의 공유 잠금을 유지합니다. */
    boolean lockSuperAdminAccess(long adminId);
}
