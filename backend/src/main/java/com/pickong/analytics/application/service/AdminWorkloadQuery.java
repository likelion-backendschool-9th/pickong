package com.pickong.analytics.application.service;

import com.pickong.feed.application.port.in.FeedAdminQueryUseCase;
import com.pickong.moderation.application.port.in.UserAdminQueryUseCase;
import com.pickong.payment.application.port.in.AdminRefundUseCase;
import com.pickong.settlement.application.port.in.AdminSettlementQueryUseCase;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminWorkloadQuery {
    private final AdminRefundUseCase refunds;
    private final AdminSettlementQueryUseCase settlements;
    private final UserAdminQueryUseCase users;
    private final FeedAdminQueryUseCase feeds;

    public AdminWorkloadQuery(AdminRefundUseCase refunds, AdminSettlementQueryUseCase settlements,
            UserAdminQueryUseCase users, FeedAdminQueryUseCase feeds) {
        this.refunds = refunds;
        this.settlements = settlements;
        this.users = users;
        this.feeds = feeds;
    }

    @Transactional(readOnly = true)
    public Counts find(long adminId) {
        return new Counts(refunds.countPending(adminId), settlements.countAwaitingPayout(adminId),
                users.countSanctionedUsers(), feeds.countHiddenContent());
    }

    public record Counts(long pendingRefunds, long scheduledSettlements, long sanctionedUsers, long hiddenContents) {}
}
