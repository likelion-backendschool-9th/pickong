package com.pickong.collection.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.REFUND_BLOCKED;

import com.pickong.collection.application.dto.PurchaseRefund;
import com.pickong.collection.application.dto.RefundCollectionSummary;
import com.pickong.collection.application.port.in.PurchaseRefundUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.policy.RefundWindowPolicy;
import com.pickong.common.error.BusinessException;
import com.pickong.payment.application.port.in.RefundRecordUseCase;
import com.pickong.payment.domain.model.Refund;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseRefundService implements PurchaseRefundUseCase {
    private final PurchasePersistencePort purchases;
    private final RefundRecordUseCase refunds;
    private final CollectionPersistencePort collections;
    private final CollectionVersionPersistencePort versions;
    private final Clock clock;

    public PurchaseRefundService(PurchasePersistencePort purchases, RefundRecordUseCase refunds,
            CollectionPersistencePort collections, CollectionVersionPersistencePort versions, Clock clock) {
        this.purchases = purchases;
        this.refunds = refunds;
        this.collections = collections;
        this.versions = versions;
        this.clock = clock;
    }

    @Override
    @Transactional
    public PurchaseRefund request(long buyerId, long purchaseId, String reason, String detail) {
        long paymentId = owned(buyerId, purchaseId).getPaymentId();
        if (!refunds.lockApprovedCollectionPayment(paymentId, buyerId)) {
            throw new BusinessException(REFUND_BLOCKED);
        }
        CollectionPurchase purchase = purchases.findOwnedForUpdate(buyerId, purchaseId)
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        OffsetDateTime requestedAt = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        if (!RefundWindowPolicy.canRequest(purchase, requestedAt)) {
            throw new BusinessException(REFUND_BLOCKED);
        }

        Refund refund = Refund.request(paymentId, buyerId, reason, detail, requestedAt);
        if (!refunds.recordRequest(refund)) {
            throw new BusinessException(REFUND_BLOCKED);
        }
        return new PurchaseRefund(purchase, RefundWindowPolicy.deadline(purchase), false, refund);
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseRefund get(long buyerId, long purchaseId) {
        return describe(owned(buyerId, purchaseId));
    }

    @Override
    public PurchaseRefund describe(CollectionPurchase purchase) {
        Refund refund = refunds.findByPaymentId(purchase.getPaymentId()).orElse(null);
        boolean refundable = refund == null && RefundWindowPolicy.canRequest(purchase, OffsetDateTime.now(clock))
                && refunds.isApprovedCollectionPayment(purchase.getPaymentId(), purchase.getUserId());
        return new PurchaseRefund(purchase, RefundWindowPolicy.deadline(purchase), refundable, refund);
    }

    @Override
    public Optional<CollectionPurchase> findPurchase(long purchaseId) {
        return purchases.findById(purchaseId);
    }

    @Override
    public Optional<CollectionPurchase> findPurchaseByPayment(long paymentId) {
        return purchases.findByPaymentId(paymentId);
    }

    @Override
    public Optional<CollectionPurchase> lockPurchaseByPayment(long paymentId) {
        return purchases.findByPaymentIdForUpdate(paymentId);
    }

    @Override
    public RefundCollectionSummary collectionSummary(CollectionPurchase purchase) {
        var publicId = collections.findPublicIdById(purchase.getCollectionId()).orElse(null);
        var title = versions.findById(purchase.getCollectionVersionId())
                .map(CollectionVersion::title).orElse(null);
        return new RefundCollectionSummary(publicId, title);
    }

    private CollectionPurchase owned(long buyerId, long purchaseId) {
        return purchases.findOwned(buyerId, purchaseId).orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
    }
}
