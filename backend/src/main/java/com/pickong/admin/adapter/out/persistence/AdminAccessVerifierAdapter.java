package com.pickong.admin.adapter.out.persistence;

import com.pickong.admin.adapter.out.persistence.repository.AdminJpaRepository;
import com.pickong.admin.application.port.in.AdminPlaceWriteAccessUseCase;
import com.pickong.admin.application.port.in.AdminSessionUseCase.Account;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import com.pickong.common.security.AdminAccessVerifier;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminAccessVerifierAdapter implements AdminAccessVerifier, AdminPlaceWriteAccessUseCase, AdminAccountPort {
    private final AdminJpaRepository admins;
    public AdminAccessVerifierAdapter(AdminJpaRepository admins) { this.admins = admins; }

    @Override
    @Transactional(readOnly = true)
    public boolean isActive(long adminId) {
        return adminId > 0 && admins.existsByIdAndStatusAndRoleIn(adminId, AdminStatus.ACTIVE.name(),
                Arrays.stream(AdminRole.values()).map(Enum::name).toList());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canCreatePlace(long adminId) {
        return adminId > 0 && admins.existsByIdAndStatusAndRoleIn(adminId, AdminStatus.ACTIVE.name(),
                List.of(AdminRole.SUPER_ADMIN.name(), AdminRole.OPERATOR.name()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Credentials> findCredentials(String username) {
        return admins.findByUsername(username).map(admin -> new Credentials(
                new Account(admin.getId(), AdminRole.valueOf(admin.getRole())),
                AdminStatus.ACTIVE.name().equals(admin.getStatus()), admin.getPasswordHash()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Account> findActiveAccount(long id) {
        return admins.findById(id).filter(admin -> AdminStatus.ACTIVE.name().equals(admin.getStatus()))
                .map(admin -> new Account(admin.getId(), AdminRole.valueOf(admin.getRole())));
    }
}
