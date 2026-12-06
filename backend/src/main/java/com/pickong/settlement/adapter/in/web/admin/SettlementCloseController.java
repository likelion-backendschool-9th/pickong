package com.pickong.settlement.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.settlement.application.port.in.SettlementCloseUseCase;
import com.pickong.settlement.domain.model.Settlement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.YearMonth;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/settlements")
public class SettlementCloseController {
    private final SettlementCloseUseCase settlements;

    public SettlementCloseController(SettlementCloseUseCase settlements) {
        this.settlements = settlements;
    }

    @PostMapping("/close")
    public ResponseEntity<CloseResponse> close(@CurrentAdmin AdminPrincipal admin, @RequestBody @Valid CloseRequest request) {
        YearMonth month = YearMonth.parse(request.period());
        if (month.getYear() == 0) throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        return settlements.close(admin.adminId(), request.sellerUsername(), month)
                .map(settlement -> ResponseEntity.ok(CloseResponse.from(settlement)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    public record CloseRequest(@NotBlank String sellerUsername,
            @NotBlank @Pattern(regexp = "[0-9]{4}-(0[1-9]|1[0-2])") String period) {
    }

    public record CloseResponse(String id, String status, int year, int month, long sales, long fees, long netAmount) {
        static CloseResponse from(Settlement s) {
            return new CloseResponse(Long.toString(s.getId()), s.getStatus().name(), s.getPeriodYear(), s.getPeriodMonth(),
                    s.getTotalSales(), s.getTotalFee(), s.getNetAmount());
        }
    }
}
