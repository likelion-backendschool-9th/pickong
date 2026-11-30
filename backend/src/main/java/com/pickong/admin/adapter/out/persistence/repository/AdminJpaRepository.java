package com.pickong.admin.adapter.out.persistence.repository;

import com.pickong.admin.adapter.out.persistence.entity.AdminJpaEntity;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminJpaRepository extends JpaRepository<AdminJpaEntity, Long> {
    Optional<AdminJpaEntity> findByUsername(String username);

    boolean existsByIdAndStatusAndRoleIn(long id, String status, Collection<String> roles);
}
