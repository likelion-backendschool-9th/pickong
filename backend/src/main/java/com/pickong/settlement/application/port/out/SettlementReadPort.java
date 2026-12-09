package com.pickong.settlement.application.port.out;

import com.pickong.settlement.application.dto.SettlementRead.*;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SettlementReadPort {
    record DetailRow(long sellerId, Entry entry) {}

    long countAwaitingPayout();
    List<Entry> list(List<String> statuses, String keyword, int offset);
    Optional<DetailRow> detail(long id);
    List<Event> events(long id, int offset);
    List<Sale> sales(Long sellerId, Long settlementId, int offset);
    List<Accrual> accruals(Long sellerId, OffsetDateTime cutoff, int offset);
    Optional<Long> sellerId(UUID publicId);
    MemberSummary memberTotals(long sellerId, long unsettled, java.math.BigDecimal feeRate);
    List<Entry> memberSettlements(long sellerId, int offset);
}
