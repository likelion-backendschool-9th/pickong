package com.pickong.admin.application.port.in;

public interface AdminFinancialAccessUseCase {
    boolean isActive(long adminId);

    /** 활성 SUPER_ADMIN. 매출 조회와 CSV 다운로드에 씀. */
    boolean isActiveSuperAdmin(long adminId);

    /** 환불 승인 · 거절 (관리자 이상). 쓰기 트랜잭션이 끝날 때까지 활성 상태와 역할을 보호합니다 */
    boolean lockFinancialWriteAccess(long adminId);

    /** 정산 마감 (최고 관리자만). 잠금 규칙은 위와 같습니다 */
    boolean lockSettlementCloseAccess(long adminId);
}
