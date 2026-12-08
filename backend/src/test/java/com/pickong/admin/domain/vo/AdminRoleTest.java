package com.pickong.admin.domain.vo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AdminRoleTest {

    @Test
    @DisplayName("최고 관리자는 관리자 · 스태프를, 관리자는 스태프만 관리하고, 스태프와 같은 등급끼리는 관리하지 못한다")
    void hierarchy() {
        assertThat(AdminRole.SUPER_ADMIN.canManage(AdminRole.OPERATOR)).isTrue();
        assertThat(AdminRole.SUPER_ADMIN.canManage(AdminRole.STAFF)).isTrue();
        assertThat(AdminRole.SUPER_ADMIN.canManage(AdminRole.SUPER_ADMIN)).isFalse();

        assertThat(AdminRole.OPERATOR.canManage(AdminRole.STAFF)).isTrue();
        assertThat(AdminRole.OPERATOR.canManage(AdminRole.OPERATOR)).isFalse();
        assertThat(AdminRole.OPERATOR.canManage(AdminRole.SUPER_ADMIN)).isFalse();

        for (AdminRole target : AdminRole.values()) {
            assertThat(AdminRole.STAFF.canManage(target)).isFalse();
        }
    }

    @Test
    @DisplayName("스태프는 회원 경고 · 기간 정지까지만, 영구 정지 · 분석 · 크리에이터 · 환불은 관리자 이상")
    void staffPermissions() {
        assertThat(AdminRole.STAFF.can(AdminPermission.SEVERE_SANCTION)).isFalse();
        assertThat(AdminRole.STAFF.can(AdminPermission.WRITE_PLACES)).isFalse();
        assertThat(AdminRole.STAFF.can(AdminPermission.VIEW_ANALYTICS)).isFalse();
        assertThat(AdminRole.STAFF.can(AdminPermission.REVIEW_CREATORS)).isFalse();
        assertThat(AdminRole.STAFF.can(AdminPermission.MANAGE_REFUNDS)).isFalse();
        assertThat(AdminRole.STAFF.can(AdminPermission.MANAGE_ADMIN_ACCOUNTS)).isFalse();

        assertThat(AdminRole.OPERATOR.can(AdminPermission.SEVERE_SANCTION)).isTrue();
        assertThat(AdminRole.OPERATOR.can(AdminPermission.MANAGE_ADMIN_ACCOUNTS)).isTrue();
    }

    @Test
    @DisplayName("정산 마감 · 등급 정의 · 매출 · 감사 기록 전체 · 역할 변경은 최고 관리자만")
    void superAdminOnly() {
        for (AdminPermission permission : new AdminPermission[] {AdminPermission.CLOSE_SETTLEMENTS,
                AdminPermission.DEFINE_CREATOR_GRADES, AdminPermission.VIEW_SALES, AdminPermission.VIEW_AUDIT_LOGS,
                AdminPermission.CHANGE_ADMIN_ROLES}) {
            assertThat(AdminRole.SUPER_ADMIN.can(permission)).isTrue();
            assertThat(AdminRole.OPERATOR.can(permission)).isFalse();
            assertThat(AdminRole.STAFF.can(permission)).isFalse();
        }
    }
}
