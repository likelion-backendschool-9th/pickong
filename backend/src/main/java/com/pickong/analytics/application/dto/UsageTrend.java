package com.pickong.analytics.application.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/** 고른 기간의 이용 추이. previous는 바로 앞의 같은 길이 기간 */
public record UsageTrend(int days, List<Day> daily, Totals previous, Activation activation, Waiting waiting, Ai ai) {

    public record Day(LocalDate date, long visitors, long signups, long feeds, long likes, long comments,
            long feedBookmarks, long placeSaves) {
    }

    public record Totals(long visitors, long signups, long feeds, long likes, long comments, long feedBookmarks,
            long placeSaves) {
    }

    /** 기간에 가입해 지금도 남아 있는 회원 중 장소를 저장한 회원과 게시물을 올린 회원 */
    public record Activation(long signups, long savedPlace, long posted) {
    }

    /** 처리를 기다리는 가장 오래된 건. 없으면 null */
    public record Waiting(OffsetDateTime oldestReportAt, OffsetDateTime oldestSubmissionAt) {
    }

    /** AI 장소 추출 호출. 비용은 설정한 단가로 계산한 예상값(USD) */
    public record Ai(long runs, long failures, BigDecimal costUsd, BigDecimal previousCostUsd) {
    }
}
