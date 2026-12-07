package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.dto.AdminIpBlockView;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminIpBlockUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.application.port.out.AdminIpBlockPort;
import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.model.AdminIpBlock;
import com.pickong.admin.domain.vo.AdminPermission;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.IpBlockDuration;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminIpBlockVerifier;
import com.pickong.common.web.ClientIp;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 화면 IP 차단 (#502). 보안 필터({@link AdminIpBlockVerifier})와 로그인이 차단 여부를 묻습니다.
 * 쓰기는 요청자 공유 잠금 → 차단 행 쓰기 잠금 순서이고, 같은 트랜잭션에서 작업 기록을 남깁니다.
 */
@Service
public class AdminIpBlockService implements AdminIpBlockUseCase, AdminIpBlockVerifier {

    static final String TARGET_TYPE = "IP_BLOCK";
    private static final int PAGE_SIZE = 50;
    private static final int MAX_PAGE = 10_000;

    private final AdminAccountPort accounts;
    private final AdminIpBlockPort blocks;
    private final AdminActionLogUseCase logs;
    private final Clock clock;

    public AdminIpBlockService(AdminAccountPort accounts, AdminIpBlockPort blocks, AdminActionLogUseCase logs, Clock clock) {
        this.accounts = accounts;
        this.blocks = blocks;
        this.logs = logs;
        this.clock = clock;
    }

    @Override
    public boolean isBlocked(String ip) {
        return ip != null && blocks.isBlocked(ip, now());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminIpBlockView> list(long actorId, boolean active, int page) {
        AdminAccount actor = accounts.findActiveAccount(actorId).filter(AdminIpBlockService::manager)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.FORBIDDEN));
        if (page < 0 || page > MAX_PAGE) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        OffsetDateTime now = now();
        return blocks.find(active, now, PAGE_SIZE, (long) page * PAGE_SIZE).stream()
                .map(row -> view(row, actor.role(), now)).toList();
    }

    @Override
    @Transactional
    public AdminIpBlockView block(long actorId, String actorIp, String ip, String duration, String reason) {
        String target = ClientIp.normalize(ip).orElseThrow(() -> new BusinessException(AdminErrorCode.INVALID_IP));
        IpBlockDuration length = IpBlockDuration.fromCode(duration)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.INVALID_INPUT));
        if (target.equals(actorIp)) {
            throw new BusinessException(AdminErrorCode.CANNOT_BLOCK_OWN_IP);
        }
        AdminAccount actor = lockManager(actorId);
        OffsetDateTime now = now();
        AdminIpBlock pending = AdminIpBlock.create(target, reason, length, actorId, actor.role(), now);
        var open = blocks.findOpenByIpForUpdate(target);
        if (open.isPresent()) {
            if (open.get().isActiveAt(now)) {
                throw new BusinessException(AdminErrorCode.ADMIN_IP_ALREADY_BLOCKED);
            }
            // 기간이 지난 차단을 닫아야 같은 IP를 다시 막을 수 있습니다 (풀리지 않은 차단은 IP당 하나)
            blocks.save(open.get().closeExpired(now));
        }
        AdminIpBlock saved = blocks.save(pending);
        logs.record(new AdminActionLogEntry(actorId, "BLOCK_ADMIN_IP", TARGET_TYPE, saved.getId(), saved.getReason(),
                "{\"ip\":\"" + target + "\",\"duration\":\"" + length.code() + "\"}", null, now));
        return single(saved.getId(), actor.role(), now);
    }

    @Override
    @Transactional
    public AdminIpBlockView release(long actorId, long blockId, String reason) {
        AdminAccount actor = lockManager(actorId);
        OffsetDateTime now = now();
        AdminIpBlock block = blocks.findByIdForUpdate(blockId)
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_IP_BLOCK_NOT_FOUND));
        if (!block.releasableBy(actor.role())) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        AdminIpBlock released = blocks.save(block.release(actorId, reason, now));
        logs.record(new AdminActionLogEntry(actorId, "UNBLOCK_ADMIN_IP", TARGET_TYPE, blockId, released.getReleaseReason(),
                "{\"ip\":\"" + released.getIp() + "\"}", null, now));
        return single(blockId, actor.role(), now);
    }

    /** 방금 바꾼 차단을 목록과 같은 모양으로 다시 읽습니다 */
    private AdminIpBlockView single(long blockId, AdminRole role, OffsetDateTime now) {
        return blocks.findRow(blockId).map(row -> view(row, role, now))
                .orElseThrow(() -> new BusinessException(AdminErrorCode.ADMIN_IP_BLOCK_NOT_FOUND));
    }

    private static AdminIpBlockView view(AdminIpBlockPort.Row row, AdminRole role, OffsetDateTime now) {
        AdminIpBlock block = row.block();
        boolean active = block.isActiveAt(now);
        return new AdminIpBlockView(block.getId(), block.getIp(), block.getReason(), row.blockedByUsername(),
                block.getBlockedByRole().name(), block.getCreatedAt(), block.getExpiresAt(), block.getReleasedAt(),
                row.releasedByUsername(), block.getReleaseReason(), active, active && block.releasableBy(role));
    }

    private static boolean manager(AdminAccount account) {
        return account.role().can(AdminPermission.MANAGE_IP_BLOCKS);
    }

    private AdminAccount lockManager(long actorId) {
        return accounts.lockActiveAccountForShare(actorId).filter(AdminIpBlockService::manager)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.FORBIDDEN));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }
}
