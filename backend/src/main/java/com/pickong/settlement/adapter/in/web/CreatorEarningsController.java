package com.pickong.settlement.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.settlement.application.dto.SettlementRead.MemberEarnings;
import com.pickong.settlement.application.port.in.CreatorEarningsUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CreatorEarningsController {
    private final CreatorEarningsUseCase earnings;

    public CreatorEarningsController(CreatorEarningsUseCase earnings) {
        this.earnings = earnings;
    }

    @GetMapping("/me/creator/earnings")
    public MemberEarnings earnings(@CurrentUser LoginUser user, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "0") int settlementPage) {
        return earnings.earnings(user.userId(), page, settlementPage);
    }
}
