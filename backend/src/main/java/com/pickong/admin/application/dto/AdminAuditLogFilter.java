package com.pickong.admin.application.dto;

import java.time.LocalDate;

/**
 * 비어 있는 조건은 null. 날짜는 한국 시간 기준이며 양 끝을 포함.
 *
 * @param adminId 한 관리자의 작업만 볼 때 (관리자 계정 상세, #502)
 */
public record AdminAuditLogFilter(String actionType, String adminUsername, LocalDate from, LocalDate to, int page,
        Long adminId) {

    public AdminAuditLogFilter(String actionType, String adminUsername, LocalDate from, LocalDate to, int page) {
        this(actionType, adminUsername, from, to, page, null);
    }

    /** 한 관리자의 작업 기록 한 쪽 */
    public static AdminAuditLogFilter ofAdmin(long adminId, int page) {
        return new AdminAuditLogFilter(null, null, null, null, page, adminId);
    }
}
