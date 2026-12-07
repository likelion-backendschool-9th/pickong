package com.pickong.admin.application.service;

import com.pickong.admin.application.port.in.AdminCreatorAccessUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.admin.application.port.in.AdminUsageAccessUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.security.AdminAccessVerifier;
import org.springframework.stereotype.Service;

@Service
public class AdminAccountAccessService implements AdminAccessVerifier, AdminPlaceWriteAccessUseCase,
        AdminCreatorAccessUseCase, AdminFinancialAccessUseCase, AdminUsageAccessUseCase {

    private final AdminAccountPort accounts;

    public AdminAccountAccessService(AdminAccountPort accounts) {
        this.accounts = accounts;
    }

    @Override
    public boolean isActive(long adminId) {
        return adminId > 0 && accounts.findActiveAccount(adminId).isPresent();
    }

    @Override
    public boolean canCreatePlace(long adminId) {
        return adminId > 0 && accounts.findActiveAccount(adminId)
                .map(account -> account.role() == AdminRole.SUPER_ADMIN || account.role() == AdminRole.OPERATOR)
                .orElse(false);
    }

    @Override
    public boolean canReviewCreatorApplications(long adminId) {
        return adminId > 0 && accounts.findActiveAccount(adminId)
                .map(account -> isOperator(account.role())).orElse(false);
    }

    @Override
    public boolean lockCreatorReviewAccess(long adminId) {
        return adminId > 0 && accounts.lockActiveAccountForShare(adminId)
                .map(account -> isOperator(account.role())).orElse(false);
    }

    @Override
    public boolean isActiveSuperAdmin(long adminId) {
        return adminId > 0 && accounts.findActiveAccount(adminId)
                .map(account -> account.role() == AdminRole.SUPER_ADMIN)
                .orElse(false);
    }

    @Override
    public boolean lockFinancialWriteAccess(long adminId) {
        return adminId > 0 && accounts.lockActiveAccountForShare(adminId)
                .map(account -> isOperator(account.role())).orElse(false);
    }

    @Override
    public boolean lockSuperAdminAccess(long adminId) {
        return adminId > 0 && accounts.lockActiveAccountForShare(adminId)
                .map(account -> account.role() == AdminRole.SUPER_ADMIN).orElse(false);
    }

    private static boolean isOperator(AdminRole role) {
        return role == AdminRole.SUPER_ADMIN || role == AdminRole.OPERATOR;
    }
}
