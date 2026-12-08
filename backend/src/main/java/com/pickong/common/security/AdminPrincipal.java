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
    /**
     * 테스트 전용: 세션 버전 0인 주체. 운영 코드는 로그인 때 받은 버전을 넣는 두 인자 생성자만 씁니다.
     * 이 생성자로 만든 주체는 비밀번호를 한 번이라도 초기화한 계정이면 바로 끊깁니다.
     */
    public AdminPrincipal(Long adminId) {
        this(adminId, 0);
    }
}
