package com.pickong.admin.application.port.in;

public interface AdminCreatorAccessUseCase {
    boolean isActive(long adminId);

    /** 크리에이터 신청 심사 · 등급 부여 (관리자 이상) */
    boolean canReviewCreatorApplications(long adminId);

    /** 회원 잠금 이후 호출하고, 쓰기 트랜잭션이 끝날 때까지 활성 상태와 역할을 보호합니다. */
    boolean lockCreatorReviewAccess(long adminId);

    /** 등급 정의 생성 · 수수료 변경 (최고 관리자만). 잠금 규칙은 위와 같습니다 */
    boolean lockCreatorGradeDefinitionAccess(long adminId);
}
