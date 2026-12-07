package com.pickong.settlement.adapter.in.web.admin;

import com.pickong.collection.application.dto.SellerSalesHistory;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.settlement.application.dto.SettlementRead.*;
import com.pickong.settlement.application.port.in.AdminSettlementQueryUseCase;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/settlements")
public class AdminSettlementQueryController {
    private final AdminSettlementQueryUseCase settlements;

    public AdminSettlementQueryController(AdminSettlementQueryUseCase settlements) {
        this.settlements = settlements;
    }

    @GetMapping
    public Page<Entry> list(@CurrentAdmin AdminPrincipal admin, @RequestParam(defaultValue = "SCHEDULED") String status,
            @RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page) {
        return settlements.list(admin.adminId(), status, q, page);
    }

    @GetMapping("/{id}")
    public Detail detail(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @RequestParam(defaultValue = "0") int salePage, @RequestParam(defaultValue = "0") int eventPage) {
        return settlements.detail(admin.adminId(), id, salePage, eventPage);
    }

    @GetMapping("/accruals")
    public Page<Accrual> accruals(@CurrentAdmin AdminPrincipal admin, @RequestParam(defaultValue = "0") int page) {
        return settlements.accruals(admin.adminId(), page);
    }

    @GetMapping("/creators/{id}/sales")
    public SellerSales sales(@CurrentAdmin AdminPrincipal admin, @PathVariable UUID id,
            @RequestParam(defaultValue = "MONTH") SellerSalesHistory.Unit unit,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "0") int salePage) {
        return settlements.sellerSales(admin.adminId(), id, unit, page, salePage);
    }
}
