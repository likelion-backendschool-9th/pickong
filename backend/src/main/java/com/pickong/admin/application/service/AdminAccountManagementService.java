package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.dto.AdminAccountView;
import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.dto.ManagedAdminAccount;
import com.pickong.admin.application.port.in.AdminAccountManagementUseCase;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.application.port.out.AdminAccountQueryPort;
import com.pickong.admin.application.port.out.AdminAuditLogQueryPort;
import com.pickong.admin.application.port.out.AdminPersistencePort;
import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.model.Admin;
import com.pickong.admin.domain.vo.AdminPermission;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.function.BiFunction;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 계정 관리 (#502). 쓰기는 요청자를 공유 잠금(활성 · 역할 고정) → 대상 쓰기 잠금 순서로 잡고,
 * 같은 트랜잭션에서 작업 기록까지 남깁니다. 정지 · 삭제된 관리자는 다음 요청에서 {@code AdminAccountStatusFilter}가 세션을 끊습니다.
 */
@Service
public class AdminAccountManagementService implements AdminAccountManagementUseCase {

    static final String TARGET_TYPE = "ADMIN";
    private static final int PAGE_SIZE = 50;
    private static final int MAX_PAGE = 10_000;

    private final AdminAccountPort accounts;
    private final AdminPersistencePort admins;
    private final AdminAccountQueryPort queries;
    private final AdminAuditLogQueryPort auditLogs;
    private final AdminActionLogUseCase logs;
    private final Clock clock;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();

    public AdminAccountManagementService(AdminAccountPort accounts, AdminPersistencePort admins,
            AdminAccountQueryPort queries, AdminAuditLogQueryPort auditLogs, AdminActionLogUseCase logs, Clock clock) {
        this.accounts = accounts;
        this.admins = admins;
        this.queries = queries;
        this.auditLogs = auditLogs;
        this.logs = logs;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ManagedAdminAccount> list(long actorId) {
        AdminAccount actor = activeManager(actorId);
        return queries.findAll().stream().filter(view -> visible(actor, view.id(), view.role()))
                .map(view -> managed(actor, view)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ManagedAdminAccount detail(long actorId, long targetId) {
        AdminAccount actor = activeManager(actorId);
        return managed(actor, visibleView(actor, targetId));
    }

    @Override
    @Transactional(readOnly = true)
    public AdminAuditLogPage actions(long actorId, long targetId, int page) {
        AdminAccount actor = activeManager(actorId);
        if (page < 0 || page > MAX_PAGE) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        visibleView(actor, targetId);
        // 다음 쪽이 있는지 알기 위해 하나 더 읽음
        List<AdminAuditLogPage.Item> items = auditLogs.find(AdminAuditLogFilter.ofAdmin(targetId, page),
                PAGE_SIZE + 1, (long) page * PAGE_SIZE);
        boolean hasNext = items.size() > PAGE_SIZE;
        return new AdminAuditLogPage(hasNext ? items.subList(0, PAGE_SIZE) : items, hasNext);
    }

    @Override
    @Transactional
    public ManagedAdminAccount create(long actorId, String username, String password, String role) {
        AdminRole newRole = parseRole(role);
        String name = Admin.normalizeUsername(username);
        Admin.checkPassword(password);
        AdminAccount actor = lockManager(actorId);
        if (!actor.role().canManage(newRole)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        if (admins.existsByUsername(name)) {
            throw new BusinessException(AdminErrorCode.ADMIN_USERNAME_TAKEN);
        }
        OffsetDateTime now = now();
        Admin created = admins.save(Admin.create(name, passwords.encode(password), newRole, actorId, now));
        record(actorId, "CREATE_ADMIN_ACCOUNT", created.getId(), null, "{\"role\":\"" + newRole.name() + "\"}", now);
        return view(actor, created.getId());
    }

    @Override
    @Transactional
    public ManagedAdminAccount suspend(long actorId, long targetId, String reason) {
        return change(actorId, targetId, "SUSPEND_ADMIN_ACCOUNT", (target, now) -> target.suspend(reason, now));
    }

    @Override
    @Transactional
    public ManagedAdminAccount restore(long actorId, long targetId) {
        return change(actorId, targetId, "RESTORE_ADMIN_ACCOUNT", Admin::restore);
    }

    @Override
    @Transactional
    public ManagedAdminAccount delete(long actorId, long targetId, String reason) {
        return change(actorId, targetId, "DELETE_ADMIN_ACCOUNT", (target, now) -> target.delete(reason, now));
    }

    @Override
    @Transactional
    public ManagedAdminAccount changeRole(long actorId, long targetId, String role) {
        AdminRole newRole = parseRole(role);
        AdminAccount actor = lockManager(actorId);
        if (!actor.role().can(AdminPermission.CHANGE_ADMIN_ROLES)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        Admin target = lockManageable(actor, targetId);
        if (!actor.role().canManage(newRole)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        OffsetDateTime now = now();
        Admin changed = target.changeRole(newRole, now);
        if (changed != target) {
            admins.save(changed);
            record(actorId, "CHANGE_ADMIN_ROLE", targetId, null,
                    "{\"from\":\"" + target.getRole().name() + "\",\"to\":\"" + newRole.name() + "\"}", now);
        }
        return view(actor, targetId);
    }

    @Override
    @Transactional
    public void resetPassword(long actorId, long targetId, String password) {
        Admin.checkPassword(password);
        AdminAccount actor = lockManager(actorId);
        Admin target = lockManageable(actor, targetId);
        OffsetDateTime now = now();
        admins.save(target.changePassword(passwords.encode(password), now));
        record(actorId, "RESET_ADMIN_PASSWORD", targetId, null, null, now);
    }

    /** 정지 · 해제 · 삭제 공통: 잠금 → 권한 → 상태 전이 → 저장 → 작업 기록 */
    private ManagedAdminAccount change(long actorId, long targetId, String action,
            BiFunction<Admin, OffsetDateTime, Admin> transition) {
        AdminAccount actor = lockManager(actorId);
        Admin target = lockManageable(actor, targetId);
        OffsetDateTime now = now();
        Admin changed = admins.save(transition.apply(target, now));
        record(actorId, action, targetId, changed.getStatusReason(), null, now);
        return view(actor, targetId);
    }

    /** 대상 행을 잠그고, 볼 수 없으면 404 · 관리할 수 없으면(본인 · 같은 등급 이상) 403 */
    private Admin lockManageable(AdminAccount actor, long targetId) {
        if (targetId <= 0) {
            throw new BusinessException(AdminErrorCode.ADMIN_NOT_FOUND);
        }
        Admin target = admins.findByIdForUpdate(targetId)
                .filter(admin -> visible(actor, admin.getId(), admin.getRole()))
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_NOT_FOUND));
        if (!manageable(actor, target.getId(), target.getRole())) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        return target;
    }

    private AdminAccountView visibleView(AdminAccount actor, long targetId) {
        return queries.findById(targetId).filter(view -> visible(actor, view.id(), view.role()))
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_NOT_FOUND));
    }

    private ManagedAdminAccount view(AdminAccount actor, long targetId) {
        return managed(actor, queries.findById(targetId).orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_NOT_FOUND)));
    }

    private static ManagedAdminAccount managed(AdminAccount actor, AdminAccountView view) {
        boolean manageable = manageable(actor, view.id(), view.role())
                && view.status() != AdminStatus.DELETED;
        return new ManagedAdminAccount(view, manageable,
                manageable && actor.role().can(AdminPermission.CHANGE_ADMIN_ROLES), view.id() == actor.id());
    }

    /** 최고 관리자는 모두, 관리자는 본인과 자기가 관리할 수 있는 등급(스태프)만 봅니다 */
    private static boolean visible(AdminAccount actor, long targetId, AdminRole targetRole) {
        return targetId == actor.id() || actor.role() == AdminRole.SUPER_ADMIN || actor.role().canManage(targetRole);
    }

    private static boolean manageable(AdminAccount actor, long targetId, AdminRole targetRole) {
        return targetId != actor.id() && actor.role().canManage(targetRole);
    }

    /** 조회: 활성이고 계정 관리 메뉴 권한이 있어야 합니다 */
    private AdminAccount activeManager(long actorId) {
        return accounts.findActiveAccount(actorId).filter(actor -> actor.role().can(AdminPermission.MANAGE_ADMIN_ACCOUNTS))
                .orElseThrow(() -> new BusinessException(CommonErrorCode.FORBIDDEN));
    }

    /** 쓰기: 요청자 행을 공유 잠금해 트랜잭션이 끝날 때까지 활성 상태와 역할이 바뀌지 않게 합니다 */
    private AdminAccount lockManager(long actorId) {
        return accounts.lockActiveAccountForShare(actorId).filter(actor -> actor.role().can(AdminPermission.MANAGE_ADMIN_ACCOUNTS))
                .orElseThrow(() -> new BusinessException(CommonErrorCode.FORBIDDEN));
    }

    private static AdminRole parseRole(String role) {
        if (role == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        try {
            return AdminRole.valueOf(role.strip());
        } catch (IllegalArgumentException e) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private void record(long actorId, String action, long targetId, String reason, String detail, OffsetDateTime now) {
        logs.record(new AdminActionLogEntry(actorId, action, TARGET_TYPE, targetId, reason, detail, null, now));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
