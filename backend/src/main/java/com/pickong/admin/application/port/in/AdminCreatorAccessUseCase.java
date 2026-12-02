package com.pickong.admin.application.port.in;

public interface AdminCreatorAccessUseCase {
    boolean isActive(long adminId);

    boolean canReviewCreatorApplications(long adminId);

    /** 회원 잠금 이후 호출하고, 쓰기 트랜잭션이 끝날 때까지 활성 상태와 역할을 보호합니다. */
    boolean lockCreatorReviewAccess(long adminId);
}
