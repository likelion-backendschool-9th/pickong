package com.pickong.admin.application.port.out;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.domain.vo.AdminRole;
import java.time.OffsetDateTime;
import java.util.Optional;

public interface AdminAccountPort {
    Optional<Credentials> findCredentials(String username);

    Optional<AdminAccount> findActiveAccount(long id);

    Optional<AdminAccount> lockActiveAccountForShare(long id);

    /** 활성이고 세션 버전이 같을 때만 역할 (매 요청 세션 확인용) */
    Optional<AdminRole> findActiveRole(long id, int sessionVersion);

    /** 상태와 상관없이 아이디 (로그아웃 기록용) */
    Optional<String> findUsername(long id);

    /** 로그인에 성공한 시각을 남깁니다 (관리자 계정 목록의 마지막 로그인) */
    void recordLogin(long id, OffsetDateTime at);

    /** @param sessionVersion 로그인에 성공하면 세션에 담는 값 */
    record Credentials(AdminAccount account, boolean active, String passwordHash, int sessionVersion) {
        @Override
        public String toString() {
            return "Admin credentials for " + account.id();
        }
    }
}
