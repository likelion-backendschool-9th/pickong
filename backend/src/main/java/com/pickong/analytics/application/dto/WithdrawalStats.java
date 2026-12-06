package com.pickong.analytics.application.dto;

import java.time.LocalDate;
import java.util.List;

/** totalUsers는 탈퇴한 회원까지 포함. 사유는 회원과 연결되지 않음 */
public record WithdrawalStats(long totalUsers, long withdrawnUsers, List<Reason> reasons, List<Month> months,
        List<Detail> recentDetails) {

    public record Reason(String reason, long count) {
    }

    /** month는 yyyy-MM */
    public record Month(String month, long count) {
    }

    public record Detail(LocalDate requestedOn, String reason, String detail) {
    }
}
