package com.pickong.settlement.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.settlement.application.port.in.SettlementTransitionUseCase;
import com.pickong.settlement.application.port.out.SettlementPersistencePort;
import com.pickong.settlement.domain.SettlementErrorCode;
import com.pickong.settlement.domain.vo.SettlementStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettlementTransitionService implements SettlementTransitionUseCase {
    private final AdminFinancialAccessUseCase admins;
    private final SettlementPersistencePort settlements;
    private final AdminActionLogUseCase audit;
    private final Clock clock;

    public SettlementTransitionService(AdminFinancialAccessUseCase admins, SettlementPersistencePort settlements,
            AdminActionLogUseCase audit, Clock clock) {
        this.admins = admins;
        this.settlements = settlements;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public SettlementStatus change(long adminId, long id, Action action, String reason) {
        requireFinancialWrite(adminId);
        if (action == Action.CANCEL_TRANSFER) throw payoutUnavailable();
        String note = reason(reason, action == Action.HOLD);
        SettlementStatus previous = settlements.lockStatus(id)
                .orElseThrow(() -> new BusinessException(SettlementErrorCode.SETTLEMENT_NOT_FOUND));
        SettlementStatus next = switch (action) {
            case HOLD -> hold(previous);
            case RELEASE -> release(id, previous);
            case CANCEL_TRANSFER -> throw payoutUnavailable();
        };
        OffsetDateTime now = OffsetDateTime.now(clock);
        settlements.updateStatus(id, previous, next, now);
        settlements.appendEvent(id, adminId, action.name(), previous.name(), next.name(), note, now);
        audit.record(new AdminActionLogEntry(adminId, action.name() + "_SETTLEMENT", "SETTLEMENT", id,
                note, previous.name() + "->" + next.name(), null, now));
        return next;
    }

    @Override
    @Transactional
    public void rejectPayout(long adminId) {
        requireFinancialWrite(adminId);
        throw payoutUnavailable();
    }

    private void requireFinancialWrite(long adminId) {
        if (!admins.lockFinancialWriteAccess(adminId)) throw new BusinessException(CommonErrorCode.FORBIDDEN);
    }

    private BusinessException payoutUnavailable() {
        return new BusinessException(SettlementErrorCode.SETTLEMENT_PAYOUT_UNAVAILABLE);
    }

    private SettlementStatus hold(SettlementStatus previous) {
        if (previous == SettlementStatus.PENDING || previous == SettlementStatus.CONFIRMED) {
            return SettlementStatus.HELD;
        }
        throw new BusinessException(SettlementErrorCode.SETTLEMENT_STATE_CONFLICT);
    }

    private SettlementStatus release(long id, SettlementStatus previous) {
        if (previous != SettlementStatus.HELD || settlements.hasCancellationHold(id)) {
            throw new BusinessException(SettlementErrorCode.SETTLEMENT_STATE_CONFLICT);
        }
        return settlements.priorManualHoldStatus(id)
                .filter(status -> status == SettlementStatus.PENDING || status == SettlementStatus.CONFIRMED)
                .orElseThrow(() -> new BusinessException(SettlementErrorCode.SETTLEMENT_STATE_CONFLICT));
    }

    private String reason(String reason, boolean required) {
        if (reason == null && !required) return null;
        String text = reason == null ? "" : reason.strip();
        int length = text.codePointCount(0, text.length());
        if (length < 2 || length > 200
                || text.codePoints().allMatch(cp -> Character.isWhitespace(cp) || Character.isSpaceChar(cp) || cp == 0x85)
                || text.indexOf(0) >= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return text;
    }
}
