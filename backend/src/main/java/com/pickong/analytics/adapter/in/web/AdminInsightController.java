package com.pickong.analytics.adapter.in.web;

import com.pickong.analytics.application.dto.ContentPerformance;
import com.pickong.analytics.application.dto.WithdrawalStats;
import com.pickong.analytics.application.port.in.AdminInsightQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminInsightController {

    private final AdminInsightQueryUseCase reports;

    public AdminInsightController(AdminInsightQueryUseCase reports) {
        this.reports = reports;
    }

    @GetMapping("/admin/stats/withdrawals")
    public WithdrawalStats withdrawals() {
        return reports.withdrawals();
    }

    @GetMapping("/admin/stats/contents")
    public ContentPerformance contents(@RequestParam(defaultValue = "0") int days, @RequestParam(defaultValue = "10") int limit) {
        return reports.contentPerformance(days, limit);
    }
}
