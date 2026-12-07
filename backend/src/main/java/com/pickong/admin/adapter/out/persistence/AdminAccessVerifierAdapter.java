package com.pickong.admin.adapter.out.persistence;

import com.pickong.admin.adapter.out.persistence.repository.AdminJpaRepository;
import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminAccessVerifierAdapter implements AdminAccountPort {
    private final AdminJpaRepository admins;
    public AdminAccessVerifierAdapter(AdminJpaRepository admins) { this.admins = admins; }

    @Override
    @Transactional(readOnly = true)
    public Optional<Credentials> findCredentials(String username) {
        return admins.findByUsername(username).map(admin -> new Credentials(
                new AdminAccount(admin.getId(), admin.getUsername(), AdminRole.valueOf(admin.getRole())),
                AdminStatus.ACTIVE.name().equals(admin.getStatus()), admin.getPasswordHash(), admin.getSessionVersion()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdminAccount> findActiveAccount(long id) {
        return admins.findById(id).filter(admin -> AdminStatus.ACTIVE.name().equals(admin.getStatus()))
                .map(admin -> new AdminAccount(admin.getId(), admin.getUsername(), AdminRole.valueOf(admin.getRole())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AdminRole> findActiveRole(long id, int sessionVersion) {
        return admins.findActiveRole(id, sessionVersion).map(AdminRole::valueOf);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AdminAccount> lockActiveAccountForShare(long id) {
        return admins.lockActiveRoleForShare(id).map(role -> new AdminAccount(id, null, AdminRole.valueOf(role)));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<String> findUsername(long id) {
        return admins.findById(id).map(admin -> admin.getUsername());
    }

    @Override
    @Transactional
    public void recordLogin(long id, OffsetDateTime at) {
        admins.updateLastLoginAt(id, at);
    }
}
