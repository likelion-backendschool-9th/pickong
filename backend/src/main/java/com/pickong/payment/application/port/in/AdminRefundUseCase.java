package com.pickong.payment.application.port.in;

import com.pickong.payment.application.dto.AdminRefund;
import java.util.List;

public interface AdminRefundUseCase {
    enum Group { PENDING, DONE }

    List<AdminRefund> list(long adminId, Group group);

    long countPending(long adminId);

    AdminRefund review(long adminId, long purchaseId, boolean approve, String rejectReason);
}
