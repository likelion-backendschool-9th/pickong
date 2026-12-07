package com.pickong.common.security;

/**
 * 인증된 관리자. 회원 {@link LoginUser}와 다른 계정입니다.
 * <p>
 * 컨트롤러는 이 주체의 id를 사용하고 요청 본문의 id는 받지 않습니다.
 *
 * @param adminId        admins.id (내부 BIGINT id)
 * @param sessionVersion 로그인할 때의 admins.session_version. 비밀번호를 초기화하면 DB 값이 올라가
 *                       이 주체는 다음 요청부터 무효가 됩니다 (#502)
 */
public record AdminPrincipal(Long adminId, int sessionVersion) {
    /** 비밀번호를 한 번도 초기화하지 않은 계정(세션 버전 0)의 주체 */
    public AdminPrincipal(Long adminId) {
        this(adminId, 0);
    }
}
