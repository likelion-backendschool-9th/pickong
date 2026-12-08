package com.pickong.admin.application.dto;

import java.time.OffsetDateTime;
import java.util.List;

public record AdminAccessLogPage(List<Item> items, boolean hasNext) {

    /**
     * @param adminId       계정 id. 없는 아이디로 실패한 기록이면 null
     * @param adminRole     계정의 지금 역할. 없으면 null
     * @param failureReason 실패일 때만 (BAD_CREDENTIALS · INACTIVE_ACCOUNT · BLOCKED_IP · TOO_MANY_ATTEMPTS)
     * @param ipBlocked     그 IP가 지금 차단 중인지
     */
    public record Item(long id, OffsetDateTime createdAt, String event, String failureReason, Long adminId, String username,
            String adminRole, String ip, String userAgent, boolean ipBlocked) {
    }
}
