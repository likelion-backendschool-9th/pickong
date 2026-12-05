package com.pickong.admin.application.dto;

import java.time.LocalDate;

/** 비어 있는 조건은 null. 날짜는 한국 시간 기준이며 양 끝을 포함 */
public record AdminAuditLogFilter(String actionType, String adminUsername, LocalDate from, LocalDate to, int page) {
}
