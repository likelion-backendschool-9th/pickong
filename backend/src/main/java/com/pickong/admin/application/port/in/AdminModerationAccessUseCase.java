package com.pickong.admin.application.port.in;

/** 회원 제재 권한 (#502). 경고 · 기간 정지는 모든 활성 관리자, 영구 정지 · 제재 해제는 관리자 이상 */
public interface AdminModerationAccessUseCase {

    /** 회원 잠금 이후 호출하고, 쓰기 트랜잭션이 끝날 때까지 활성 상태와 역할을 보호합니다. */
    boolean lockSevereSanctionAccess(long adminId);

    boolean lockContentModerationAccess(long adminId);

    boolean lockCollectionSaleAccess(long adminId);
}
