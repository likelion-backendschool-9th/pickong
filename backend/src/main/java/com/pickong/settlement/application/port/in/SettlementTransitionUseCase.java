package com.pickong.settlement.application.port.in;

import com.pickong.settlement.domain.vo.SettlementStatus;

public interface SettlementTransitionUseCase {
    enum Action { HOLD, RELEASE, CANCEL_TRANSFER }

    SettlementStatus change(long adminId, long id, Action action, String reason);

    void rejectPayout(long adminId);
}
