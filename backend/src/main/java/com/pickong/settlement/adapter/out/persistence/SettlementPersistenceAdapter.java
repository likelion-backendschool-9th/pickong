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
    public Optional<SettlementStatus> lockStatus(long id) {
        var state = jdbc.query("SELECT status FROM creator_settlements WHERE id = ? FOR UPDATE",
                (rs, row) -> SettlementStatus.valueOf(rs.getString(1)), id);
        return state.stream().findFirst();
    }

    @Override
    public Optional<SettlementStatus> priorManualHoldStatus(long id) {
        return jdbc.query("""
                SELECT from_status FROM settlement_events WHERE settlement_id = ? AND action = 'HOLD'
                 ORDER BY id DESC LIMIT 1
                """, (rs, row) -> SettlementStatus.valueOf(rs.getString(1)), id).stream().findFirst();
    }

    @Override
    public boolean hasCancellationHold(long id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM settlement_cancellation_adjustments
                                WHERE settlement_id = ? AND disposition = 'PAYOUT_HELD')
                """, Boolean.class, id));
    }

    @Override
    public void updateStatus(long id, SettlementStatus expected, SettlementStatus next, OffsetDateTime now) {
        int count = jdbc.update("""
                UPDATE creator_settlements SET status = ?, updated_at = ? WHERE id = ? AND status = ?
                """, next.name(), now, id, expected.name());
        if (count != 1) throw new IllegalStateException("정산 상태 변경에 실패했습니다.");
    }

    @Override
    public void recordExternalCancellation(long settlementId, long purchaseId, OffsetDateTime now) {
        CreatorSettlementJpaEntity settlement = rows.lock(settlementId).orElseThrow();
        entities.refresh(settlement);
        SettlementStatus previous = SettlementStatus.valueOf(settlement.getStatus());
        boolean paid = previous == SettlementStatus.PAID;
        String disposition = paid ? "PAID_REVIEW_REQUIRED" : "PAYOUT_HELD";
        if (rows.recordCancellation(purchaseId, settlementId, disposition, now) != 1) return;
        if (!paid && previous != SettlementStatus.HELD) {
            settlement.hold(now);
            rows.flush();
        }
        appendEvent(settlementId, null, "EXTERNAL_CANCELLATION", previous.name(), settlement.getStatus(),
                disposition + " #" + purchaseId, now);
    }
}
