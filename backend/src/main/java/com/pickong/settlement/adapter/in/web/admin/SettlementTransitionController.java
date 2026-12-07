package com.pickong.settlement.adapter.in.web.admin;

import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.settlement.application.port.in.SettlementTransitionUseCase;
import com.pickong.settlement.application.port.in.SettlementTransitionUseCase.Action;
import com.pickong.settlement.domain.vo.SettlementStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/settlements")
public class SettlementTransitionController {
    private final SettlementTransitionUseCase settlements;

    public SettlementTransitionController(SettlementTransitionUseCase settlements) {
        this.settlements = settlements;
    }

    @PostMapping("/{id}")
    public TransitionResponse change(@CurrentAdmin AdminPrincipal admin, @PathVariable long id,
            @Valid @RequestBody Request request) {
        return new TransitionResponse(Long.toString(id), settlements.change(admin.adminId(), id, request.action(), request.reason()));
    }

    @PostMapping({"/transfers", "/paid"})
    public void payoutUnavailable(@CurrentAdmin AdminPrincipal admin) {
        settlements.rejectPayout(admin.adminId());
    }

    public record Request(@NotNull Action action, String reason) {}
    public record TransitionResponse(String id, SettlementStatus status) {}
}
