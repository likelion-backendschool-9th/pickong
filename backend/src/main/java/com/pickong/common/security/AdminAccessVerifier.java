package com.pickong.common.security;

import java.util.Optional;

/** 보안 필터용 SPI. 계정 소유 모듈이 활성 상태를 검증하며 common은 관리자 테이블을 모릅니다. */
public interface AdminAccessVerifier {
    /**
     * 활성 관리자의 역할 이름(SUPER_ADMIN · OPERATOR · STAFF). 없거나 정지 · 삭제면 empty이고,
     * 세션 버전이 DB 값과 다르면(로그인 뒤 비밀번호 초기화) 역시 empty입니다.
     * 필터가 이 값으로 {@link AdminAuthorities#ofRole} 권한을 붙여 경로별 인가에 씁니다.
     */
    Optional<String> activeRole(long adminId, int sessionVersion);
}
