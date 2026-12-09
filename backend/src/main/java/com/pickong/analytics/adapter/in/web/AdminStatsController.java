package com.pickong.analytics.adapter.in.web;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import com.pickong.analytics.application.dto.ServiceStats;
import com.pickong.analytics.application.service.AdminWorkloadQuery;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.analytics.application.port.in.ServiceStatsQueryUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminStatsController {

    private final ServiceStatsQueryUseCase stats;

    private final AdminWorkloadQuery workload;

    public AdminStatsController(ServiceStatsQueryUseCase stats, AdminWorkloadQuery workload) {
        this.stats = stats;
        this.workload = workload;
    }

    @GetMapping("/admin/stats")
    public Response get(@CurrentAdmin AdminPrincipal admin) {
        return new Response(stats.getStats(), workload.find(admin.adminId()));
    }

    public record Response(@JsonUnwrapped ServiceStats stats, @JsonUnwrapped AdminWorkloadQuery.Counts workload) {}
}
