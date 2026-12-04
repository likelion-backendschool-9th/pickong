package com.pickong.collection.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.ALREADY_PURCHASED;
import static com.pickong.collection.domain.CollectionErrorCode.BUYER_NOT_ACTIVE;
import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_NOT_ON_SALE;
import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_PRICE_MISMATCH;
import static com.pickong.collection.domain.CollectionErrorCode.CREATOR_FEE_RATE_UNAVAILABLE;
import static com.pickong.collection.domain.CollectionErrorCode.CREATOR_SELLING_NOT_ALLOWED;
import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.SELF_COLLECTION_PURCHASE;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.application.service.CollectionVersionService;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.policy.PurchaseFee;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.dto.SellerEligibility;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseGrantService implements PurchaseGrantUseCase {
    private final PurchasePersistencePort purchases;
    private final CollectionPersistencePort collections;
    private final CollectionVersionService versions;
    private final SellerQueryUseCase sellers;
    private final UserStatusUseCase users;
    private final Clock clock;

    public PurchaseGrantService(PurchasePersistencePort purchases, CollectionPersistencePort collections,
            CollectionVersionService versions, SellerQueryUseCase sellers, UserStatusUseCase users, Clock clock) {
        this.purchases = purchases;
        this.collections = collections;
        this.versions = versions;
        this.sellers = sellers;
        this.users = users;
        this.clock = clock;
    }

    @Override
    @Transactional
    public CollectionPurchase grant(GrantPurchaseCommand command) {
        if (command == null || command.paymentId() <= 0 || command.buyerId() <= 0 || command.collectionId() <= 0
                || command.purchasedAt() == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        var existing = purchases.findByPaymentId(command.paymentId());
        if (existing.isPresent()) {
            return existing.get();
        }
        Collection preview = collections.findActiveById(command.collectionId())
                .orElseThrow(() -> new BusinessException(COLLECTION_NOT_FOUND));
        long sellerId = preview.getOwnerId();
        if (sellerId == command.buyerId()) {
            throw new BusinessException(SELF_COLLECTION_PURCHASE);
        }
        SellerEligibility eligibility = lockBuyerAndSeller(command.buyerId(), sellerId);
        if (!eligibility.canSell()) {
            throw new BusinessException(CREATOR_SELLING_NOT_ALLOWED);
        }
        if (eligibility.feeRate() == null) {
            throw new BusinessException(CREATOR_FEE_RATE_UNAVAILABLE);
        }
        Collection collection = collections.findActiveByIdForUpdate(command.collectionId())
                .orElseThrow(() -> new BusinessException(COLLECTION_NOT_FOUND));
        ensureOnSale(collection, sellerId, command.amount());
        if (purchases.existsActive(command.buyerId(), collection.getId())) {
            throw new BusinessException(ALREADY_PURCHASED);
        }
        long versionId = versions.createOrReuse(sellerId, collection.getPublicId());
        var purchase = CollectionPurchase.grant(collection.getId(), command.buyerId(), sellerId, command.paymentId(),
                versionId,
                command.amount(), eligibility.feeRate(), PurchaseFee.amount(command.amount(), eligibility.feeRate()),
                command.purchasedAt());
        try {
            return purchases.insert(purchase);
        } catch (DataIntegrityViolationException exception) {
            // 같은 트랜잭션에서 다시 조회하면 PostgreSQL이 이미 중단한 상태일 수 있습니다.
            // 같은 결제 재시도는 위의 선조회가 담당하고, 동시에 들어온 요청은 UNIQUE가 한 건만 남깁니다.
            throw new BusinessException(ALREADY_PURCHASED);
        }
    }

    @Override
    @Transactional
    public CollectionPurchase refundByPayment(long paymentId) {
        if (paymentId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        CollectionPurchase purchase = purchases.findByPaymentIdForUpdate(paymentId)
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        if (purchase.getStatus() == PurchaseStatus.REFUNDED) {
            return purchase;
        }
        return purchases.refund(purchase, OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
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

    private static void ensureOnSale(Collection collection, long sellerId, int amount) {
        if (!collection.isOwnedBy(sellerId) || collection.isHidden() || !collection.isSaleEnabled()
                || collection.getPrice() == null || collection.getVisibility() != Visibility.PUBLIC) {
            throw new BusinessException(COLLECTION_NOT_ON_SALE);
        }
        if (collection.getPrice() != amount) {
            throw new BusinessException(COLLECTION_PRICE_MISMATCH);
        }
    }
}
