package com.pickong.admin.application.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record AdminAuditLogPage(List<Item> items, boolean hasNext) {

    /** targetName은 대상이 회원(@아이디), 장소(이름), 관리자(아이디)일 때만 있음 */
    public record Item(long id, OffsetDateTime createdAt, String adminUsername, String adminRole, String actionType,
            String targetType, Long targetId, String targetName, String reason, String detail, Long sourceReportId) {
    }
}
