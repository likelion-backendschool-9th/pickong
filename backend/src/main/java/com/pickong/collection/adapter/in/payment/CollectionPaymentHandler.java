package com.pickong.collection.adapter.in.payment;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.Collection;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.dto.SellerEligibility;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.payment.application.port.out.PaymentPurposeHandler;
import com.pickong.payment.domain.vo.PaymentPurpose;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.util.UUID;
import org.springframework.stereotype.Component;

import static com.pickong.collection.domain.CollectionErrorCode.ALREADY_PURCHASED;
import static com.pickong.collection.domain.CollectionErrorCode.BUYER_NOT_ACTIVE;
import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_NOT_ON_SALE;
import static com.pickong.collection.domain.CollectionErrorCode.CREATOR_FEE_RATE_UNAVAILABLE;
import static com.pickong.collection.domain.CollectionErrorCode.CREATOR_SELLING_NOT_ALLOWED;
import static com.pickong.collection.domain.CollectionErrorCode.SELF_COLLECTION_PURCHASE;

/** 컬렉션 결제 준비와 승인 이후 구매 권한 부여. PG 호출은 하지 않습니다. */
@Component
public class CollectionPaymentHandler implements PaymentPurposeHandler {
    private final PurchaseGrantUseCase grants;
    private final CollectionPersistencePort collections;
    private final PurchasePersistencePort purchases;
    private final SellerQueryUseCase sellers;
    private final UserStatusUseCase users;

    public CollectionPaymentHandler(PurchaseGrantUseCase grants, CollectionPersistencePort collections,
            PurchasePersistencePort purchases, SellerQueryUseCase sellers, UserStatusUseCase users) {
        this.grants = grants;
        this.collections = collections;
        this.purchases = purchases;
        this.sellers = sellers;
        this.users = users;
    }

    @Override
    public PaymentPurpose purpose() {
        return PaymentPurpose.COLLECTION;
    }

    @Override
    public long resolveTarget(String rawTarget) {
        UUID publicId;
        try {
            publicId = UUID.fromString(rawTarget);
        } catch (RuntimeException exception) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return collections.findActiveForUpdate(publicId).orElseThrow(() -> new BusinessException(COLLECTION_NOT_FOUND))
                .getId();
    }

    @Override
    public String presentTarget(long targetId) {
        return collections.findPublicIdById(targetId).map(UUID::toString).orElse(null);
    }

    @Override
    public Long grantedReferenceId(long paymentId) {
        return purchases.findByPaymentId(paymentId).map(purchase -> purchase.getId()).orElse(null);
    }

    @Override
    public Preparation prepare(long userId, long targetId) {
        Collection preview = collections.findActiveById(targetId).orElseThrow(() -> new BusinessException(COLLECTION_NOT_FOUND));
        long sellerId = preview.getOwnerId();
        if (sellerId == userId) {
            throw new BusinessException(SELF_COLLECTION_PURCHASE);
        }
        SellerEligibility eligibility = lockBuyerAndSeller(userId, sellerId);
        if (!eligibility.canSell()) {
            throw new BusinessException(CREATOR_SELLING_NOT_ALLOWED);
        }
        if (eligibility.feeRate() == null) {
            throw new BusinessException(CREATOR_FEE_RATE_UNAVAILABLE);
        }
        Collection collection = collections.findActiveByIdForUpdate(targetId)
                .orElseThrow(() -> new BusinessException(COLLECTION_NOT_FOUND));
        if (!collection.isOwnedBy(sellerId) || collection.isHidden() || !collection.isSaleEnabled()
                || collection.getPrice() == null || collection.getVisibility() != Visibility.PUBLIC) {
            throw new BusinessException(COLLECTION_NOT_ON_SALE);
        }
        if (purchases.existsActive(userId, collection.getId())) {
            throw new BusinessException(ALREADY_PURCHASED);
        }
        return new Preparation(collection.getPrice(), collection.getTitle());
    }

    @Override
    public void onApproved(PaidOrder paidOrder) {
        if (paidOrder == null || paidOrder.purpose() != PaymentPurpose.COLLECTION) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        grants.grant(new GrantPurchaseCommand(paidOrder.paymentId(), paidOrder.userId(), paidOrder.targetId(),
                paidOrder.amount(), paidOrder.approvedAt()));
    }

    @Override
    public void onRefunded(long paymentId) {
        grants.refundByPayment(paymentId);
    }

    private SellerEligibility lockBuyerAndSeller(long buyerId, long sellerId) {
        if (buyerId < sellerId) {
            requireActiveBuyer(buyerId);
            return sellers.lockEligibility(sellerId);
        }
        SellerEligibility eligibility = sellers.lockEligibility(sellerId);
        requireActiveBuyer(buyerId);
        return eligibility;
    }

    private void requireActiveBuyer(long buyerId) {
        if (!users.isActiveForUpdate(buyerId)) {
            throw new BusinessException(BUYER_NOT_ACTIVE);
        }
    }
}
