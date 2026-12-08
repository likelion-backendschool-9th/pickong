package com.pickong.admin.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.ErrorCode;
import java.time.OffsetDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminTest {
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-07T03:00:00Z");

    @Test
    @DisplayName("새 계정은 ACTIVE이고 만든 관리자를 기록한다. 최고 관리자는 만들 수 없다")
    void create() {
        Admin staff = Admin.create(" staff01 ", "hash", AdminRole.STAFF, 1L, NOW);
        assertThat(staff.getUsername()).isEqualTo("staff01");
        assertThat(staff.getStatus()).isEqualTo(AdminStatus.ACTIVE);
        assertThat(staff.getCreatedBy()).isEqualTo(1L);
        assertThatThrownBy(() -> Admin.create("boss02", "hash", AdminRole.SUPER_ADMIN, 1L, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("아이디는 영문 소문자로 시작하는 4~30자, 비밀번호는 8자 이상 72바이트 이하에 영문과 숫자를 함께")
    void formats() {
        assertCode(() -> Admin.normalizeUsername("abc"), AdminErrorCode.INVALID_ADMIN_USERNAME);
        assertCode(() -> Admin.normalizeUsername("Staff01"), AdminErrorCode.INVALID_ADMIN_USERNAME);
        assertCode(() -> Admin.normalizeUsername("1staff"), AdminErrorCode.INVALID_ADMIN_USERNAME);
        assertThat(Admin.normalizeUsername("ops.kim-01")).isEqualTo("ops.kim-01");

        assertCode(() -> Admin.checkPassword("abc1234"), AdminErrorCode.INVALID_ADMIN_PASSWORD);
        assertCode(() -> Admin.checkPassword("abcdefgh"), AdminErrorCode.INVALID_ADMIN_PASSWORD);
        assertCode(() -> Admin.checkPassword("12345678"), AdminErrorCode.INVALID_ADMIN_PASSWORD);
        assertCode(() -> Admin.checkPassword("a1" + "가".repeat(24)), AdminErrorCode.INVALID_ADMIN_PASSWORD);
        Admin.checkPassword("abcd1234");
    }

    @Test
    @DisplayName("정지는 사유가 필요하고 ACTIVE에서만, 해제는 정지 상태에서만 된다")
    void suspendAndRestore() {
        Admin active = staff();
        assertCode(() -> active.suspend("  ", NOW), AdminErrorCode.INVALID_ADMIN_REASON);
        assertCode(() -> active.suspend("가".repeat(201), NOW), AdminErrorCode.INVALID_ADMIN_REASON);
        assertCode(() -> active.restore(NOW), AdminErrorCode.ADMIN_STATUS_CONFLICT);

        Admin suspended = active.suspend(" 반복된 오처리 ", NOW);
        assertThat(suspended.getStatus()).isEqualTo(AdminStatus.DISABLED);
        assertThat(suspended.getStatusReason()).isEqualTo("반복된 오처리");
        assertThat(suspended.getStatusChangedAt()).isEqualTo(NOW);
        assertCode(() -> suspended.suspend("다시", NOW), AdminErrorCode.ADMIN_STATUS_CONFLICT);

        Admin restored = suspended.restore(NOW.plusDays(1));
        assertThat(restored.isActive()).isTrue();
        assertThat(restored.getStatusReason()).isNull();
    }

    @Test
    @DisplayName("삭제는 정지 상태에서도 되고, 삭제된 계정은 어떤 변경도 할 수 없다")
    void delete() {
        Admin deleted = staff().suspend("정지", NOW).delete("퇴사", NOW);
        assertThat(deleted.isDeleted()).isTrue();
        assertThat(deleted.getStatusReason()).isEqualTo("퇴사");
        assertCode(() -> deleted.delete("다시", NOW), AdminErrorCode.ADMIN_STATUS_CONFLICT);
        assertCode(() -> deleted.restore(NOW), AdminErrorCode.ADMIN_STATUS_CONFLICT);
        assertCode(() -> deleted.changeRole(AdminRole.OPERATOR, NOW), AdminErrorCode.ADMIN_STATUS_CONFLICT);
        assertCode(() -> deleted.changePassword("hash2", NOW), AdminErrorCode.ADMIN_STATUS_CONFLICT);
    }

    @Test
    @DisplayName("비밀번호를 초기화하면 세션 버전이 올라 기존 세션이 끊긴다. 정지 · 역할 변경은 버전을 바꾸지 않는다")
    void changePasswordBumpsSessionVersion() {
        Admin staff = staff();
        assertThat(staff.getSessionVersion()).isZero();
        Admin changed = staff.changePassword("hash2", NOW);
        assertThat(changed.getPasswordHash()).isEqualTo("hash2");
        assertThat(changed.getSessionVersion()).isEqualTo(1);
        assertThat(changed.changePassword("hash3", NOW).getSessionVersion()).isEqualTo(2);
        assertThat(changed.suspend("정지", NOW).getSessionVersion()).isEqualTo(1);
        assertThat(changed.changeRole(AdminRole.OPERATOR, NOW).getSessionVersion()).isEqualTo(1);
    }

    @Test
    @DisplayName("역할은 관리자 ↔ 스태프 사이에서만 바꾸고, 같은 역할이면 그대로 둔다")
    void changeRole() {
        Admin staff = staff();
        assertThat(staff.changeRole(AdminRole.STAFF, NOW)).isSameAs(staff);
        assertThat(staff.changeRole(AdminRole.OPERATOR, NOW).getRole()).isEqualTo(AdminRole.OPERATOR);
        assertThatThrownBy(() -> staff.changeRole(AdminRole.SUPER_ADMIN, NOW)).isInstanceOf(IllegalArgumentException.class);
    }

    private static Admin staff() {
        return Admin.create("staff01", "hash", AdminRole.STAFF, 1L, NOW).toBuilder().id(5L).build();
    }

    private static void assertCode(ThrowingCallable action, ErrorCode code) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                exception -> assertThat(exception.getErrorCode()).isEqualTo(code));
    }
}
