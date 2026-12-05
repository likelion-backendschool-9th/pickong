package com.pickong.admin.adapter.in.web;

import com.pickong.admin.application.dto.AdminAuditLogFilter;
import com.pickong.admin.application.dto.AdminAuditLogPage;
import com.pickong.admin.application.port.in.AdminAuditLogQueryUseCase;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AdminAuditLogController {

    private final AdminAuditLogQueryUseCase logs;

    public AdminAuditLogController(AdminAuditLogQueryUseCase logs) {
        this.logs = logs;
    }

    @GetMapping("/admin/audit-logs")
    public AdminAuditLogPage list(@CurrentAdmin AdminPrincipal admin,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String adminUsername,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page) {
        return logs.list(admin.adminId(), new AdminAuditLogFilter(blankToNull(action), blankToNull(adminUsername), from, to, page));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
