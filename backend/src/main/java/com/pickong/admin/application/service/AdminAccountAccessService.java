package com.pickong.admin.application.service;

import com.pickong.admin.application.port.in.AdminCreatorAccessUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.admin.application.port.in.AdminModerationAccessUseCase;
import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.admin.application.port.in.AdminUsageAccessUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.domain.vo.AdminPermission;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.security.AdminAccessVerifier;
import java.util.Optional;
import org.springframework.stereotype.Service;

/**
 * 다른 모듈이 쓰는 관리자 권한 확인. 기준은 {@link AdminPermission} 한 곳입니다 (#502).
 * lock로 시작하는 메서드는 호출자 트랜잭션에서 관리자 행을 공유 잠금해, 처리 중에 정지 · 역할 변경이 끼어들지 않게 합니다.
 */
@Service
public class AdminAccountAccessService implements AdminAccessVerifier, AdminPlaceWriteAccessUseCase,
        AdminCreatorAccessUseCase, AdminFinancialAccessUseCase, AdminModerationAccessUseCase, AdminUsageAccessUseCase {

    private final AdminAccountPort accounts;

    public AdminAccountAccessService(AdminAccountPort accounts) {
        this.accounts = accounts;
    }

    @Override
    public Optional<String> activeRole(long adminId, int sessionVersion) {
        return adminId > 0 ? accounts.findActiveRole(adminId, sessionVersion).map(AdminRole::name) : Optional.empty();
    }

    @Override
    public boolean isActive(long adminId) {
        return adminId > 0 && accounts.findActiveAccount(adminId).isPresent();
    }

    @Override
    public boolean canCreatePlace(long adminId) {
        return has(adminId, AdminPermission.WRITE_PLACES);
    }

    @Override
    public boolean canReviewCreatorApplications(long adminId) {
        return has(adminId, AdminPermission.REVIEW_CREATORS);
    }

    @Override
    public boolean lockCreatorReviewAccess(long adminId) {
        return lockHas(adminId, AdminPermission.REVIEW_CREATORS);
    }

    @Override
    public boolean lockCreatorGradeDefinitionAccess(long adminId) {
        return lockHas(adminId, AdminPermission.DEFINE_CREATOR_GRADES);
    }

    @Override
    public boolean isActiveSuperAdmin(long adminId) {
        return has(adminId, AdminPermission.VIEW_SALES);
    }

    @Override
    public boolean lockFinancialWriteAccess(long adminId) {
        return lockHas(adminId, AdminPermission.MANAGE_REFUNDS);
    }

    @Override
    public boolean lockSettlementCloseAccess(long adminId) {
        return lockHas(adminId, AdminPermission.CLOSE_SETTLEMENTS);
    }

    @Override
    public boolean lockSuperAdminAccess(long adminId) {
        return lockHas(adminId, AdminPermission.MANAGE_API_LIMITS);
    }

    @Override
    public boolean lockSevereSanctionAccess(long adminId) {
        return lockHas(adminId, AdminPermission.SEVERE_SANCTION);
    }

    @Override
    public boolean lockContentModerationAccess(long adminId) {
        return adminId > 0 && accounts.lockActiveAccountForShare(adminId).isPresent();
    }

    @Override
    public boolean lockCollectionSaleAccess(long adminId) {
        return lockHas(adminId, AdminPermission.MANAGE_COLLECTION_SALES);
    }

    private boolean has(long adminId, AdminPermission permission) {
        return adminId > 0 && accounts.findActiveAccount(adminId)
                .map(account -> account.role().can(permission)).orElse(false);
    }

    private boolean lockHas(long adminId, AdminPermission permission) {
        return adminId > 0 && accounts.lockActiveAccountForShare(adminId)
                .map(account -> account.role().can(permission)).orElse(false);
    }
}
