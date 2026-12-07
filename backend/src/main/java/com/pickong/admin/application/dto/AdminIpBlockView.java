package com.pickong.admin.application.dto;

import java.time.OffsetDateTime;

/**
 * IP 차단 한 줄 (#502).
 *
 * @param active     지금 차단 중인지 (풀지 않았고 기간이 남음)
 * @param releasable 요청한 관리자가 풀 수 있는지 (차단 중이고, 최고 관리자이거나 관리자가 막은 것)
 */
public record AdminIpBlockView(long id, String ip, String reason, String blockedBy, String blockedByRole,
        OffsetDateTime createdAt, OffsetDateTime expiresAt, OffsetDateTime releasedAt, String releasedBy, String releaseReason,
        boolean active, boolean releasable) {
}
