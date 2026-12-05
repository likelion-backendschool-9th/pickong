package com.pickong.analytics.adapter.in.web;

import com.pickong.analytics.application.dto.ServiceStats;
import com.pickong.analytics.application.port.in.ServiceStatsQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminStatsController {

    private final ServiceStatsQueryUseCase stats;

    public AdminStatsController(ServiceStatsQueryUseCase stats) {
        this.stats = stats;
    }

    @GetMapping("/admin/stats")
    public ServiceStats get() {
        return stats.getStats();
    }
}
