package com.pickong.admin.application.service;

import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.security.AdminAccessVerifier;
import org.springframework.stereotype.Service;

@Service
public class AdminAccountAccessService implements AdminAccessVerifier, AdminPlaceWriteAccessUseCase {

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
}
