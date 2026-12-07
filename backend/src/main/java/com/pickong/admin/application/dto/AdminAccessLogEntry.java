package com.pickong.admin.application.dto;

import com.pickong.admin.domain.vo.AdminAccessEvent;
import com.pickong.admin.domain.vo.AdminLoginFailure;
import java.time.OffsetDateTime;

/** 접속 기록 한 건 입력 (#502). adminId는 아이디가 맞는 계정이 없으면 null */
public record AdminAccessLogEntry(Long adminId, String username, AdminAccessEvent event, AdminLoginFailure failureReason,
        String ip, String userAgent, OffsetDateTime createdAt) {

    /** 아이디 50자, 브라우저 정보 500자까지만 남깁니다 */
    public AdminAccessLogEntry {
        username = cut(username, 50);
        userAgent = userAgent == null || userAgent.isBlank() ? null : cut(userAgent.strip(), 500);
    }

    private static String cut(String value, int max) {
        String text = value == null ? "" : value;
        return text.length() > max ? text.substring(0, max) : text;
    }
}
