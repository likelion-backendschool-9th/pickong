package com.pickong.analytics.application.port.in;

import com.pickong.analytics.application.dto.UsageTrend;

public interface UsageTrendQueryUseCase {

    /** days는 7, 30, 90. 오늘을 포함해 한국 날짜로 셈 */
    UsageTrend getTrend(int days);
}
