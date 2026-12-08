package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminAccessLogFilter;
import com.pickong.admin.application.dto.AdminAccessLogPage;

/**
 * 관리자 접속 기록 조회 (#502). 최고 관리자는 모두, 관리자는 본인 · 스태프 · 없는 아이디로 실패한 기록만 봅니다.
 * 스태프는 FORBIDDEN.
 */
public interface AdminAccessLogQueryUseCase {
    AdminAccessLogPage list(long actorId, AdminAccessLogFilter filter);
}
