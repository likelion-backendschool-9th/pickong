package com.pickong.analytics.adapter.in.web;

import com.pickong.analytics.application.dto.UsageTrend;
import com.pickong.analytics.application.port.in.UsageTrendQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UsageTrendController {

    private final UsageTrendQueryUseCase usage;

    public UsageTrendController(UsageTrendQueryUseCase usage) {
        this.usage = usage;
    }

    @GetMapping("/admin/stats/usage")
    public UsageTrend get(@RequestParam(defaultValue = "30") int days) {
        return usage.getTrend(days);
    }
}
