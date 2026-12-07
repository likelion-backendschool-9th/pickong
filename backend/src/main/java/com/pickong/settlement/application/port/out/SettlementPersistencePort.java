package com.pickong.settlement.application.port.out;

import com.pickong.settlement.domain.model.Settlement;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Optional;

public interface SettlementPersistencePort {
    Optional<Settlement> find(long sellerId, YearMonth period);

    Optional<Settlement> latest(long sellerId);

    boolean insert(Settlement settlement);

    void lockSellerClose(long sellerId);

    void appendEvent(long settlementId, Long adminId, String action, String before, String after,
            String reason, OffsetDateTime now);

    boolean autoRunComplete(YearMonth period);

    void completeAutoRun(YearMonth period, OffsetDateTime now);

    void recordExternalCancellation(long settlementId, long purchaseId, OffsetDateTime now);
}
