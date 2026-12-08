package com.pickong.inquiry.adapter.in.web;

import com.pickong.inquiry.application.dto.InquiryStats;
import com.pickong.inquiry.application.port.in.AdminInquiryStatsUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminInquiryStatsController {

    private final AdminInquiryStatsUseCase stats;

    public AdminInquiryStatsController(AdminInquiryStatsUseCase stats) {
        this.stats = stats;
    }

    /** days는 7, 30, 90. 빠지면 30이고 그 밖이면 400. 권한은 /admin/stats/** 경로 규칙을 따름 */
    @GetMapping("/admin/stats/inquiries")
    public InquiryStats stats(@RequestParam(defaultValue = "30") int days) {
        return stats.stats(days);
    }
}
