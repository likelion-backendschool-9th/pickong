package com.pickong.analytics.application.port.in;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;

public interface AdminInsightQueryUseCase {

    WithdrawalStats withdrawals();

    /** 지금 공개 중인 게시물 기준 상위 10개씩 */
    ContentPerformance contentPerformance();
}
