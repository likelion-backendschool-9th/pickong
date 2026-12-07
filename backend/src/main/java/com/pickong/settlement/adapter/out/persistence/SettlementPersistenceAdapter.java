package com.pickong.settlement.adapter.out.persistence;

import com.pickong.settlement.adapter.out.persistence.entity.CreatorSettlementJpaEntity;
import com.pickong.settlement.adapter.out.persistence.repository.CreatorSettlementJpaRepository;
import com.pickong.settlement.application.port.out.SettlementPersistencePort;
import com.pickong.settlement.domain.model.Settlement;
import com.pickong.settlement.domain.vo.SettlementStatus;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class SettlementPersistenceAdapter implements SettlementPersistencePort {
    private final CreatorSettlementJpaRepository rows;
    private final EntityManager entities;

    public SettlementPersistenceAdapter(CreatorSettlementJpaRepository rows, EntityManager entities) {
        this.rows = rows;
        this.entities = entities;
    }

    @Override
    public Optional<Settlement> find(long sellerId, YearMonth period) {
        return rows.findByCreatorIdAndPeriodYearAndPeriodMonth(sellerId, period.getYear(), period.getMonthValue())
                .map(CreatorSettlementJpaEntity::toDomain);
    }

    @Override
    public Optional<Settlement> latest(long sellerId) {
        return rows.findFirstByCreatorIdOrderByPeriodYearDescPeriodMonthDesc(sellerId)
                .map(CreatorSettlementJpaEntity::toDomain);
    }

    @Override
    public boolean insert(Settlement s) {
        return rows.insert(s.getCreatorId(), s.getPeriodYear(), s.getPeriodMonth(), s.getTotalSales(), s.getTotalFee(),
                s.getNetAmount(), s.getCreatedAt()) == 1;
    }

    @Override
    public void recordExternalCancellation(long settlementId, long purchaseId, OffsetDateTime now) {
        CreatorSettlementJpaEntity settlement = rows.lock(settlementId).orElseThrow();
        entities.refresh(settlement);
        boolean paid = SettlementStatus.PAID.name().equals(settlement.getStatus());
        String disposition = paid ? "PAID_REVIEW_REQUIRED" : "PAYOUT_HELD";
        if (rows.recordCancellation(purchaseId, settlementId, disposition, now) == 1
                && !paid && !SettlementStatus.HELD.name().equals(settlement.getStatus())) {
            settlement.hold(now);
            rows.flush();
        }
    }
}
