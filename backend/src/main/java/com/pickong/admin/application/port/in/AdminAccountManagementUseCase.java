package com.pickong.admin.application.port.in;

import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.dto.ManagedAdminAccount;
import java.util.List;

/**
 * 관리자 · 스태프 계정 관리 (#502). actorId는 요청한 관리자입니다.
 * <ul>
 *   <li>최고 관리자: 모든 계정을 보고, 관리자 · 스태프를 만들고 정지 · 해제 · 삭제 · 역할 변경 · 비밀번호 초기화</li>
 *   <li>관리자: 본인과 스태프만 보고, 스태프만 위 작업 (역할 변경 제외)</li>
 *   <li>스태프: 403 FORBIDDEN</li>
 * </ul>
 * 볼 수 없는 계정은 404 ADMIN_NOT_FOUND, 볼 수는 있지만 관리할 수 없으면 403 FORBIDDEN입니다.
 * 모든 변경은 작업 기록(target_type=ADMIN)에 남습니다.
 */
public interface AdminAccountManagementUseCase {

    List<ManagedAdminAccount> list(long actorId);

    ManagedAdminAccount detail(long actorId, long targetId);

    /** 그 관리자가 한 작업 기록. 최신순 50건씩 */
    AdminAuditLogPage actions(long actorId, long targetId, int page);

    /** role은 OPERATOR 또는 STAFF */
    ManagedAdminAccount create(long actorId, String username, String password, String role);

    ManagedAdminAccount suspend(long actorId, long targetId, String reason);

    ManagedAdminAccount restore(long actorId, long targetId);

    ManagedAdminAccount delete(long actorId, long targetId, String reason);

    /** 최고 관리자만. role은 OPERATOR 또는 STAFF */
    ManagedAdminAccount changeRole(long actorId, long targetId, String role);

    void resetPassword(long actorId, long targetId, String password);
}
