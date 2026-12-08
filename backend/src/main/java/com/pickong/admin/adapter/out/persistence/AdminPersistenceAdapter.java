package com.pickong.admin.adapter.out.persistence;

import com.pickong.admin.adapter.out.persistence.entity.AdminJpaEntity;
import com.pickong.admin.adapter.out.persistence.repository.AdminJpaRepository;
import com.pickong.admin.application.port.out.AdminPersistencePort;
import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.model.Admin;
import com.pickong.common.error.BusinessException;
import jakarta.persistence.EntityManager;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class AdminPersistenceAdapter implements AdminPersistencePort {
    private final AdminJpaRepository admins;
    private final EntityManager entityManager;

    public AdminPersistenceAdapter(AdminJpaRepository admins, EntityManager entityManager) {
        this.admins = admins;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<Admin> findByIdForUpdate(long id) {
        return admins.findByIdForUpdate(id).map(entity -> {
            // 같은 트랜잭션에서 먼저 읽은 엔티티도 잠금 뒤의 최신 값으로 판단합니다.
            entityManager.refresh(entity);
            return entity.toDomain();
        });
    }

    @Override
    public boolean existsByUsername(String username) {
        return admins.existsByUsername(username);
    }

    /** saveAndFlush로 바로 실행해, 아이디 UNIQUE 위반을 여기서 알맞은 오류로 바꿉니다 */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Admin save(Admin admin) {
        try {
            return admins.saveAndFlush(AdminJpaEntity.from(admin)).toDomain();
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("uk_admins_username")) {
                throw new BusinessException(AdminErrorCode.ADMIN_USERNAME_TAKEN);
            }
            throw e;
        }
    }
}
