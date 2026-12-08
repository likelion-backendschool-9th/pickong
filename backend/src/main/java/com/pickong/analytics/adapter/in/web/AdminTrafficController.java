package com.pickong.analytics.adapter.in.web;

import com.pickong.analytics.application.dto.InflowReport;
import com.pickong.analytics.application.dto.RetentionReport;
import com.pickong.analytics.application.dto.ReturningEngagementReport;
import com.pickong.analytics.application.port.in.ReturningEngagementUseCase;
import com.pickong.analytics.application.port.in.TrafficQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminTrafficController {

    private final TrafficQueryUseCase traffic;
    private final ReturningEngagementUseCase engagement;

    public AdminTrafficController(TrafficQueryUseCase traffic, ReturningEngagementUseCase engagement) {
        this.traffic = traffic;
        this.engagement = engagement;
    }

    @GetMapping("/admin/stats/inflow")
    public InflowReport inflow(@RequestParam(defaultValue = "30") int days) {
        return traffic.inflow(days);
    }

    @GetMapping("/admin/stats/retention")
    public RetentionReport retention() {
        return traffic.retention();
    }

    @GetMapping("/admin/stats/returning-engagement")
    public ReturningEngagementReport returningEngagement() {
        return engagement.report();
    }
}
