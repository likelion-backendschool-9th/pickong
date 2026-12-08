package com.pickong.admin.adapter.out.persistence.entity;

import com.pickong.admin.domain.model.Admin;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * admins 테이블 JPA 엔티티.
 * 관리자 계정 정보를 저장한다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "admins")
public class AdminJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "username", nullable = false, unique = true)
    private String username;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    /** 관리자 역할. 값 목록: SUPER_ADMIN, OPERATOR, STAFF */
    @Column(name = "role", nullable = false, length = 20)
    private String role;

    /** 계정 상태. 값 목록: ACTIVE, DISABLED(정지), DELETED(삭제) */
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    /** 정지 · 삭제 사유. ACTIVE면 null */
    @Column(name = "status_reason", length = 200)
    private String statusReason;

    @Column(name = "status_changed_at")
    private OffsetDateTime statusChangedAt;

    /** 이 계정을 만든 관리자 id (admins.id). SQL로 넣은 계정은 null */
    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    @Column(name = "session_version", nullable = false)
    private int sessionVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    /** domain 모델을 저장할 행으로 바꿉니다. (새 계정이면 id는 null → DB가 채움) */
    public static AdminJpaEntity from(Admin admin) {
        AdminJpaEntity entity = new AdminJpaEntity();
        entity.id = admin.getId();
        entity.username = admin.getUsername();
        entity.passwordHash = admin.getPasswordHash();
        entity.role = admin.getRole().name();
        entity.status = admin.getStatus().name();
        entity.statusReason = admin.getStatusReason();
        entity.statusChangedAt = admin.getStatusChangedAt();
        entity.createdBy = admin.getCreatedBy();
        entity.lastLoginAt = admin.getLastLoginAt();
        entity.sessionVersion = admin.getSessionVersion();
        entity.createdAt = admin.getCreatedAt();
        entity.updatedAt = admin.getUpdatedAt();
        return entity;
    }

    public Admin toDomain() {
        return Admin.builder()
                .id(id)
                .username(username)
                .passwordHash(passwordHash)
                .role(AdminRole.valueOf(role))
                .status(AdminStatus.valueOf(status))
                .statusReason(statusReason)
                .statusChangedAt(statusChangedAt)
                .createdBy(createdBy)
                .lastLoginAt(lastLoginAt)
                .sessionVersion(sessionVersion)
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .build();
    }
}
