package com.pickong.admin.domain.vo;

/**
 * 관리자 역할. 위에서부터 최고 관리자 → 관리자 → 스태프 순으로 등급이 높습니다 (#502).
 * <ul>
 *   <li>최고 관리자는 관리자 · 스태프 · 회원을, 관리자는 스태프 · 회원을, 스태프는 회원만 관리합니다.</li>
 *   <li>메뉴 · 기능별 권한은 {@link AdminPermission}에 최소 등급으로 정합니다.</li>
 * </ul>
 */
public enum AdminRole {
    /** 최고 관리자 (1명). 화면에서 만들거나 정지 · 삭제할 수 없습니다 */
    SUPER_ADMIN(3),
    /** 관리자 */
    OPERATOR(2),
    /** 스태프. 회원 · 콘텐츠 · 신고 · 장소 제보 담당 */
    STAFF(1);

    private final int level;

    AdminRole(int level) {
        this.level = level;
    }

    /** 이 역할이 그 권한을 가지는지: 권한의 최소 등급 이상이면 true */
    public boolean can(AdminPermission permission) {
        return level >= permission.minimum().level;
    }

    /** other보다 등급이 높은지. 같은 등급(자기 자신 포함)이면 false */
    public boolean outranks(AdminRole other) {
        return level > other.level;
    }

    /**
     * 이 역할이 target 역할의 계정을 관리(생성 · 정지 · 해제 · 삭제 · 비밀번호 초기화)할 수 있는지.
     * 계정 관리 권한이 있고 등급이 더 높아야 합니다. 최고 관리자는 아무도 관리할 수 없습니다.
     */
    public boolean canManage(AdminRole target) {
        return can(AdminPermission.MANAGE_ADMIN_ACCOUNTS) && outranks(target) && target != SUPER_ADMIN;
    }
}
