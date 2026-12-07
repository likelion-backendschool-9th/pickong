package com.pickong.analytics.application.port.in;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;

public interface AdminInsightQueryUseCase {

    WithdrawalStats withdrawals();

    /**
     * 지금 공개 중인 게시물 기준. days는 0(전체), 7, 30, 90. limit은 10 또는 100이고 네 목록에 같이 적용됩니다.
     * 기간이 있으면 그 안에 생긴 반응·게시물·저장만 셉니다. 한국 날짜로 오늘을 포함합니다.
     */
    ContentPerformance contentPerformance(int days, int limit);

    /** 전체 기간, 상위 10개. */
    default ContentPerformance contentPerformance() {
        return contentPerformance(0, 10);
    }
}
