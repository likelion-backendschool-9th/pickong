package com.pickong.settlement.application.service;

import com.pickong.collection.application.dto.LinkedPurchaseRefunded;
import com.pickong.settlement.application.port.out.SettlementPersistencePort;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettlementCancellationService {
    private final SettlementPersistencePort settlements;
    private final Clock clock;

    public SettlementCancellationService(SettlementPersistencePort settlements, Clock clock) {
        this.settlements = settlements;
        this.clock = clock;
    }

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onPurchaseRefunded(LinkedPurchaseRefunded event) {
        settlements.recordExternalCancellation(event.settlementId(), event.purchaseId(), OffsetDateTime.now(clock));
    }
}
