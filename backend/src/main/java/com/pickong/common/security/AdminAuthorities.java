package com.pickong.common.security;

/**
 * 관리자 인증에 붙는 권한 이름 (#502).
 * <ul>
 *   <li>{@code ROLE_ADMIN}: 모든 활성 관리자. 관리자 API 기본 조건</li>
 *   <li>{@code ADMIN_ROLE_<역할>}: 역할별 경로 인가용. {@link AdminAccountStatusFilter}가 매 요청 DB의 역할로 붙입니다</li>
 * </ul>
 */
public final class AdminAuthorities {
    public static final String ADMIN = "ROLE_ADMIN";
    public static final String SUPER_ADMIN = ofRole("SUPER_ADMIN");
    public static final String OPERATOR = ofRole("OPERATOR");
    public static final String STAFF = ofRole("STAFF");

    private AdminAuthorities() {
    }

    public static String ofRole(String role) {
        return "ADMIN_ROLE_" + role;
    }
}
