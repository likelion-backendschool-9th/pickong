package com.pickong.analytics.adapter.in.web;

import com.pickong.analytics.application.dto.AdminExplore;
import com.pickong.analytics.application.port.in.AdminExploreQueryUseCase;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminExploreController {

    private final AdminExploreQueryUseCase explore;

    public AdminExploreController(AdminExploreQueryUseCase explore) {
        this.explore = explore;
    }

    @GetMapping("/admin/stats/regions")
    public List<AdminExplore.Region> regions() {
        return explore.regions();
    }

    @GetMapping("/admin/stats/region-shapes")
    public List<AdminExplore.Shape> regionShapes() {
        return explore.regionShapes();
    }

    @GetMapping("/admin/stats/activity")
    public List<AdminExplore.Event> activity() {
        return explore.recentActivity();
    }

    @GetMapping("/admin/stats/heatmap")
    public AdminExplore.Heatmap heatmap(@RequestParam(defaultValue = "30") int days) {
        return explore.heatmap(days);
    }
}
