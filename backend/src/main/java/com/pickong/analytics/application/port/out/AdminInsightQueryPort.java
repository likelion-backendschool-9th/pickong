package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;

public interface AdminInsightQueryPort {

    WithdrawalStats withdrawals();

    ContentPerformance contentPerformance();
}
