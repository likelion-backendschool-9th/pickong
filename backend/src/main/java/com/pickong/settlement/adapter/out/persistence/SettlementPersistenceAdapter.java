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
import org.springframework.jdbc.core.JdbcTemplate;

@Component
public class SettlementPersistenceAdapter implements SettlementPersistencePort {
    private final CreatorSettlementJpaRepository rows;
    private final EntityManager entities;
    private final JdbcTemplate jdbc;

    public SettlementPersistenceAdapter(CreatorSettlementJpaRepository rows, EntityManager entities, JdbcTemplate jdbc) {
        this.rows = rows;
        this.entities = entities;
        this.jdbc = jdbc;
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
    public void lockSellerClose(long sellerId) {
        jdbc.queryForObject("SELECT 1 FROM pg_advisory_xact_lock(hashtextextended('settlement-close:' || ?, 0))",
                Integer.class, Long.toString(sellerId));
    }

    @Override
    public void appendEvent(long id, Long adminId, String action, String before, String after,
            String reason, OffsetDateTime now) {
        jdbc.update("""
                INSERT INTO settlement_events (settlement_id, admin_id, action, from_status, to_status, reason, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, adminId, action, before, after, reason, now);
    }

    @Override
    public boolean autoRunComplete(YearMonth period) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM settlement_auto_runs WHERE period = ?)", Boolean.class, period.atDay(1)));
    }

    @Override
    public void completeAutoRun(YearMonth period, OffsetDateTime now) {
        jdbc.update("INSERT INTO settlement_auto_runs (period, completed_at) VALUES (?, ?) ON CONFLICT DO NOTHING",
                period.atDay(1), now);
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
