package com.pickong.monitoring.adapter.in.web;

import com.pickong.monitoring.application.dto.SystemStatus;
import com.pickong.monitoring.application.port.in.SystemStatusUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminSystemStatusController {

    private final SystemStatusUseCase status;

    public AdminSystemStatusController(SystemStatusUseCase status) {
        this.status = status;
    }

    @GetMapping("/admin/system-status")
    public SystemStatus get() {
        return status.getStatus();
    }
}
