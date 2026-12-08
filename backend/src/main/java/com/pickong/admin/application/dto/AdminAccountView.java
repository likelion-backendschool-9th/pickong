package com.pickong.admin.application.dto;

import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.admin.domain.vo.AdminStatus;
import java.time.OffsetDateTime;

/**
 * 관리자 계정 목록 · 상세 한 줄 (#502).
 *
 * @param createdByUsername 이 계정을 만든 관리자 아이디. SQL로 넣은 계정이면 null
 * @param actionCount       이 관리자가 남긴 작업 기록 수
 * @param lastActionAt      마지막 작업 시각. 없으면 null
 */
public record AdminAccountView(long id, String username, AdminRole role, AdminStatus status, String statusReason,
        OffsetDateTime statusChangedAt, String createdByUsername, OffsetDateTime lastLoginAt, OffsetDateTime createdAt,
        long actionCount, OffsetDateTime lastActionAt) {
}
