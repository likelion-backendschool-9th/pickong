package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.dto.AdminLogin;

public interface AdminSessionUseCase {
    /**
     * 아이디 · 비밀번호 로그인. 성공 · 실패를 접속 기록에 남깁니다(#502).
     * 차단된 IP면 403 ADMIN_IP_BLOCKED, 그 밖의 실패는 사유와 상관없이 401입니다.
     */
    AdminLogin authenticate(String username, String password, String clientAddress, String userAgent);

    AdminAccount activeAccount(long adminId);

    /** 로그아웃 기록. 세션이 없던 요청(adminId null)은 남기지 않습니다 */
    void recordLogout(Long adminId, String clientAddress, String userAgent);
}
