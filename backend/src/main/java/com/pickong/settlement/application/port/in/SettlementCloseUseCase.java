package com.pickong.settlement.application.port.in;

import com.pickong.settlement.domain.model.Settlement;
import java.time.YearMonth;
import java.util.Optional;

public interface SettlementCloseUseCase {
    Optional<Settlement> close(long adminId, String sellerUsername, YearMonth period);

    void closeAutomatically(long sellerId, YearMonth period);
}
