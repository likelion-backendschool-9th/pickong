package com.pickong.settlement.application.port.in;

import com.pickong.collection.application.dto.SellerSalesHistory;
import com.pickong.settlement.application.dto.SettlementRead.*;
import java.util.UUID;

public interface AdminSettlementQueryUseCase {
    long countAwaitingPayout(long adminId);
    Page<Entry> list(long adminId, String status, String keyword, int page);
    Detail detail(long adminId, long id, int salePage, int eventPage);
    Page<Accrual> accruals(long adminId, int page);
    SellerSales sellerSales(long adminId, UUID id, SellerSalesHistory.Unit unit, int page, int salePage);
}
