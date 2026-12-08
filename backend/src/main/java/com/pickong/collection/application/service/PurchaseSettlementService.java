package com.pickong.collection.application.service;

import com.pickong.collection.application.port.in.PurchaseSettlementUseCase;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.policy.RefundWindowPolicy;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.payment.application.port.in.RefundRecordUseCase;
import com.pickong.payment.domain.vo.RefundStatus;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class PurchaseSettlementService implements PurchaseSettlementUseCase {
    private final PurchasePersistencePort purchases;
    private final RefundRecordUseCase refunds;

    public PurchaseSettlementService(PurchasePersistencePort purchases, RefundRecordUseCase refunds) {
        this.purchases = purchases;
        this.refunds = refunds;
    }

    @Override
    public List<Sale> lockEligibleSales(long sellerId, OffsetDateTime cutoff) {
        return purchases.lockUnsettledSales(sellerId, cutoff.minusHours(RefundWindowPolicy.WINDOW_HOURS))
                .stream().filter(purchase -> eligible(purchase, cutoff))
                .map(purchase -> new Sale(purchase.getId(), purchase.getAmount(), purchase.getFeeAmount())).toList();
    }

    private boolean eligible(CollectionPurchase purchase, OffsetDateTime cutoff) {
        // 결제는 잠그지 않습니다. 결제·환불 쓰기 경로 또한 판정 전에 동일한 구매 행을 잠급니다.
        return purchase.getStatus() == PurchaseStatus.ACTIVE && purchase.getSettlementId() == null
                && !RefundWindowPolicy.deadline(purchase).isAfter(cutoff)
                && refunds.isApprovedCollectionPayment(purchase.getPaymentId(), purchase.getUserId())
                && refunds.findByPaymentId(purchase.getPaymentId())
                        .map(refund -> refund.getStatus() == RefundStatus.REJECTED).orElse(true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> candidateSellers(OffsetDateTime cutoff, long after, int limit) {
        return purchases.candidateSellers(cutoff.minusHours(RefundWindowPolicy.WINDOW_HOURS), after, limit);
    }

    @Override
    public void linkSettlement(long settlementId, List<Sale> sales) {
        if (purchases.linkSettlement(settlementId, sales.stream().map(Sale::purchaseId).toList()) != sales.size()) {
            throw new IllegalStateException("정산 대상 구매 연결에 실패했습니다.");
        }
    }
}
