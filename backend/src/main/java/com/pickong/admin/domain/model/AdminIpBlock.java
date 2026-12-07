package com.pickong.admin.domain.model;

import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.IpBlockDuration;
import com.pickong.common.error.BusinessException;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 관리자 화면 IP 차단 (#502). 차단된 IP는 관리자 로그인 · /admin API를 쓸 수 없습니다. 회원 서비스는 막지 않습니다.
 * <ul>
 *   <li>기간이 지나면 저절로 풀린 것으로 봅니다(expiresAt). 무기한이면 expiresAt이 null입니다.</li>
 *   <li>해제: 최고 관리자는 모두, 관리자는 관리자가 막은 것만 풉니다.</li>
 * </ul>
 */
@Getter
@Builder(toBuilder = true)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class AdminIpBlock {
    private Long id;
    private String ip;
    private String reason;
    private long blockedBy;
    /** 차단한 당시 역할 */
    private AdminRole blockedByRole;
    private OffsetDateTime createdAt;
    private OffsetDateTime expiresAt;
    private OffsetDateTime releasedAt;
    private Long releasedBy;
    private String releaseReason;

    public static AdminIpBlock create(String ip, String reason, IpBlockDuration duration, long blockedBy, AdminRole role,
            OffsetDateTime now) {
        if (role != AdminRole.SUPER_ADMIN && role != AdminRole.OPERATOR) {
            throw new IllegalArgumentException("최고 관리자와 관리자만 IP를 차단합니다.");
        }
        return AdminIpBlock.builder()
                .ip(ip)
                .reason(Admin.normalizeReason(reason))
                .blockedBy(blockedBy)
                .blockedByRole(role)
                .createdAt(now)
                .expiresAt(duration.length().map(now::plus).orElse(null))
                .build();
    }

    /** 그 시각에 차단 중인지: 풀지 않았고 기간이 남음 */
    public boolean isActiveAt(OffsetDateTime now) {
        return releasedAt == null && (expiresAt == null || now.isBefore(expiresAt));
    }

    /** 이 역할이 이 차단을 풀 수 있는지 */
    public boolean releasableBy(AdminRole role) {
        return role == AdminRole.SUPER_ADMIN || (role == AdminRole.OPERATOR && blockedByRole == AdminRole.OPERATOR);
    }

    /** 수동 해제. 이미 풀렸거나 기간이 지났으면 ADMIN_IP_BLOCK_ENDED. 사유는 선택 */
    public AdminIpBlock release(long releasedBy, String reason, OffsetDateTime now) {
        if (!isActiveAt(now)) {
            throw new BusinessException(AdminErrorCode.ADMIN_IP_BLOCK_ENDED);
        }
        String note = reason == null || reason.isBlank() ? null : Admin.normalizeReason(reason);
        return toBuilder().releasedAt(now).releasedBy(releasedBy).releaseReason(note).build();
    }

    /** 기간이 지난 차단을 닫습니다(같은 IP를 다시 막기 전에). 해제 시각은 만료 시각입니다 */
    public AdminIpBlock closeExpired(OffsetDateTime now) {
        if (releasedAt != null || isActiveAt(now)) {
            return this;
        }
        return toBuilder().releasedAt(expiresAt).build();
    }
}
