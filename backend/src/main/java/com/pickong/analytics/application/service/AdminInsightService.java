package com.pickong.analytics.application.service;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.in.AdminInsightQueryUseCase;
import com.pickong.analytics.application.port.out.AdminInsightQueryPort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminInsightService implements AdminInsightQueryUseCase {

    private final AdminInsightQueryPort reports;

    public AdminInsightService(AdminInsightQueryPort reports) {
        this.reports = reports;
    }

    @Override
    public WithdrawalStats withdrawals() {
        return reports.withdrawals();
    }

    @Override
    public ContentPerformance contentPerformance() {
        return reports.contentPerformance();
    }
}
