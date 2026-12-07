package com.pickong.moderation.application.dto;

import java.util.List;

/** 한 회원에게 들어온 신고. latest는 최신순으로 limit까지입니다. */
public record ReceivedReports(List<ReceivedReport> latest, long total) {
    public ReceivedReports {
        latest = List.copyOf(latest);
    }
}
