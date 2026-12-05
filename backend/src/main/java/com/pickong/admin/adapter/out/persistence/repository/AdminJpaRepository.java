package com.pickong.admin.adapter.out.persistence.repository;

import com.pickong.admin.adapter.out.persistence.entity.AdminJpaEntity;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminJpaRepository extends JpaRepository<AdminJpaEntity, Long> {
    Optional<AdminJpaEntity> findByUsername(String username);

    @Query(value = "SELECT role FROM admins WHERE id = :id AND status = 'ACTIVE' FOR SHARE", nativeQuery = true)
    Optional<String> lockActiveRoleForShare(@Param("id") long id);

    boolean existsByIdAndStatusAndRoleIn(long id, String status, Collection<String> roles);
}
