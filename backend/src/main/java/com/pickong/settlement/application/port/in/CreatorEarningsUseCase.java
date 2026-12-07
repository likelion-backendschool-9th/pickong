package com.pickong.settlement.application.port.in;

import com.pickong.settlement.application.dto.SettlementRead.MemberEarnings;

public interface CreatorEarningsUseCase {
    MemberEarnings earnings(long userId, int page, int settlementPage);
}
