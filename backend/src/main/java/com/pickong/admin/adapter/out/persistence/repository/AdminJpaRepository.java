package com.pickong.admin.adapter.out.persistence.repository;

import com.pickong.admin.adapter.out.persistence.entity.AdminJpaEntity;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AdminJpaRepository extends JpaRepository<AdminJpaEntity, Long> {
    Optional<AdminJpaEntity> findByUsername(String username);

    boolean existsByUsername(String username);

    @Query(value = "SELECT role FROM admins WHERE id = :id AND status = 'ACTIVE' FOR SHARE", nativeQuery = true)
    Optional<String> lockActiveRoleForShare(@Param("id") long id);

    @Query(value = "SELECT role FROM admins WHERE id = :id AND status = 'ACTIVE' AND session_version = :sessionVersion",
            nativeQuery = true)
    Optional<String> findActiveRole(@Param("id") long id, @Param("sessionVersion") int sessionVersion);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AdminJpaEntity a where a.id = :id")
    Optional<AdminJpaEntity> findByIdForUpdate(@Param("id") long id);

    @Modifying
    @Query(value = "UPDATE admins SET last_login_at = :at WHERE id = :id", nativeQuery = true)
    int updateLastLoginAt(@Param("id") long id, @Param("at") OffsetDateTime at);

    boolean existsByIdAndStatusAndRoleIn(long id, String status, Collection<String> roles);
}
