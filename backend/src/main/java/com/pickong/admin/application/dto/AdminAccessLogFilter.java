package com.pickong.admin.application.dto;

import java.time.LocalDate;

/** 접속 기록 조건 (#502). 비어 있으면 null, 날짜는 한국 시간 기준 양 끝 포함 */
public record AdminAccessLogFilter(String event, String ip, String username, Long adminId, LocalDate from, LocalDate to, int page) {
}
