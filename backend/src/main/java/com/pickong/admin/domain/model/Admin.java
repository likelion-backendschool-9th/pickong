package com.pickong.admin.domain.model;

import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import com.pickong.common.error.BusinessException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 관리자 계정 애그리거트. 역할(SUPER_ADMIN · OPERATOR · STAFF)과 상태(ACTIVE · DISABLED · DELETED).
 * <p>
 * 누가 누구를 관리할 수 있는지는 {@link AdminRole#canManage}가, 상태 전이는 이 클래스가 정합니다 (#502).
 * <ul>
 *   <li>정지(DISABLED)는 사유와 함께 무기한이며, 상위 관리자가 해제(ACTIVE)합니다.</li>
 *   <li>삭제(DELETED)는 되돌릴 수 없습니다. 작업 기록이 이 계정을 가리켜서 행은 남기고, 아이디도 다시 쓰지 않습니다.</li>
 * </ul>
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class Admin {
    private Long id;
    private String username;
    private String passwordHash;
    private AdminRole role;
    private AdminStatus status;
    /** 정지 · 삭제 사유. ACTIVE면 null */
    private String statusReason;
    private OffsetDateTime statusChangedAt;
    /** 이 계정을 만든 관리자 id. SQL로 직접 넣은 계정은 null */
    private Long createdBy;
    private OffsetDateTime lastLoginAt;
    /** 세션 버전. 비밀번호를 초기화하면 올라가고, 로그인 때 받은 값과 다른 세션은 끊깁니다 */
    private int sessionVersion;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    /** 아이디: 영문 소문자로 시작, 4~30자, 영문 소문자 · 숫자 · _ . - */
    private static final Pattern USERNAME = Pattern.compile("^[a-z][a-z0-9._-]{3,29}$");
    public static final int PASSWORD_MIN = 8;
    /** BCrypt가 72바이트까지만 비교하므로 그 이상은 받지 않습니다 (로그인과 같음) */
    public static final int PASSWORD_MAX_BYTES = 72;
    public static final int REASON_MAX = 200;

    /**
     * 새 관리자 · 스태프 계정을 만듭니다. 최고 관리자는 만들 수 없습니다(한 명만 둠).
     * 비밀번호 형식은 {@link #checkPassword}로 먼저 확인하고 해시만 넘깁니다.
     */
    public static Admin create(String username, String passwordHash, AdminRole role, long createdBy, OffsetDateTime now) {
        if (role == null || role == AdminRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("관리자 또는 스태프만 만들 수 있습니다.");
        }
        return Admin.builder()
                .username(normalizeUsername(username))
                .passwordHash(passwordHash)
                .role(role)
                .status(AdminStatus.ACTIVE)
                .createdBy(createdBy)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    /** 아이디 규칙: 앞뒤 공백 제거 후 형식 검사. 대문자는 받지 않습니다(로그인 아이디와 정확히 같아야 해서) */
    public static String normalizeUsername(String username) {
        String value = username == null ? "" : username.strip();
        if (!USERNAME.matcher(value).matches()) {
            throw new BusinessException(AdminErrorCode.INVALID_ADMIN_USERNAME);
        }
        return value;
    }

    /** 비밀번호 규칙: 8자 이상, 72바이트 이하, 영문과 숫자를 모두 포함. 앞뒤 공백도 비밀번호로 봅니다 */
    public static void checkPassword(String password) {
        if (password == null || password.codePointCount(0, password.length()) < PASSWORD_MIN
                || password.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES
                || password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            throw new BusinessException(AdminErrorCode.INVALID_ADMIN_PASSWORD);
        }
    }

    /** 정지 · 삭제 사유: 앞뒤 공백을 지우고, 비었거나 200자(코드 포인트)를 넘으면 INVALID_ADMIN_REASON */
    public static String normalizeReason(String reason) {
        String value = reason == null ? "" : reason.strip();
        if (value.isEmpty() || value.codePointCount(0, value.length()) > REASON_MAX) {
            throw new BusinessException(AdminErrorCode.INVALID_ADMIN_REASON);
        }
        return value;
    }

    public boolean isActive() {
        return status == AdminStatus.ACTIVE;
    }

    public boolean isDeleted() {
        return status == AdminStatus.DELETED;
    }

    /** 정지: ACTIVE만 가능. 사유는 필수입니다. 정지되면 다음 요청부터 세션이 끊깁니다 */
    public Admin suspend(String reason, OffsetDateTime now) {
        requireStatus(AdminStatus.ACTIVE);
        return toBuilder().status(AdminStatus.DISABLED).statusReason(normalizeReason(reason))
                .statusChangedAt(now).updatedAt(now).build();
    }

    /** 정지 해제: DISABLED만 가능 */
    public Admin restore(OffsetDateTime now) {
        requireStatus(AdminStatus.DISABLED);
        return toBuilder().status(AdminStatus.ACTIVE).statusReason(null).statusChangedAt(now).updatedAt(now).build();
    }

    /** 삭제: 이미 삭제된 계정이 아니면 정지 상태에서도 가능. 되돌릴 수 없습니다 */
    public Admin delete(String reason, OffsetDateTime now) {
        requireNotDeleted();
        return toBuilder().status(AdminStatus.DELETED).statusReason(normalizeReason(reason))
                .statusChangedAt(now).updatedAt(now).build();
    }

    /** 역할 변경: 관리자 ↔ 스태프만. 최고 관리자로 올리거나 최고 관리자를 바꿀 수 없습니다 */
    public Admin changeRole(AdminRole newRole, OffsetDateTime now) {
        requireNotDeleted();
        if (newRole == null || newRole == AdminRole.SUPER_ADMIN || role == AdminRole.SUPER_ADMIN) {
            throw new IllegalArgumentException("관리자와 스태프 사이에서만 역할을 바꿀 수 있습니다.");
        }
        if (newRole == role) {
            return this;
        }
        return toBuilder().role(newRole).updatedAt(now).build();
    }

    /**
     * 비밀번호 초기화: 삭제된 계정은 불가. 형식은 {@link #checkPassword}로 먼저 확인합니다.
     * 세션 버전을 올려 이미 로그인한 세션은 다음 요청부터 끊깁니다.
     */
    public Admin changePassword(String passwordHash, OffsetDateTime now) {
        requireNotDeleted();
        return toBuilder().passwordHash(passwordHash).sessionVersion(sessionVersion + 1).updatedAt(now).build();
    }

    private void requireStatus(AdminStatus expected) {
        if (status != expected) {
            throw new BusinessException(AdminErrorCode.ADMIN_STATUS_CONFLICT);
        }
    }

    private void requireNotDeleted() {
        if (status == AdminStatus.DELETED) {
            throw new BusinessException(AdminErrorCode.ADMIN_STATUS_CONFLICT);
        }
    }
}
