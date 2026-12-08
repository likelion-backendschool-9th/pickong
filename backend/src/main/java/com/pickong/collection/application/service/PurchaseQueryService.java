package com.pickong.collection.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_SNAPSHOT_CLOSED;
import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_SNAPSHOT_HIDDEN;
import static com.pickong.collection.domain.CollectionErrorCode.REFUND_BLOCKED;

import com.pickong.collection.application.dto.PurchaseHistoryItem;
import com.pickong.collection.application.dto.PurchaseSnapshot;
import com.pickong.collection.application.port.in.PurchaseQueryUseCase;
import com.pickong.collection.application.port.in.PurchaseRefundUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.payment.application.port.in.RefundRecordUseCase;
import com.pickong.payment.domain.model.Refund;
import com.pickong.payment.domain.vo.RefundStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PurchaseQueryService implements PurchaseQueryUseCase {
    private final PurchasePersistencePort purchases;
    private final CollectionPersistencePort collections;
    private final CollectionVersionPersistencePort versions;
    private final RefundRecordUseCase refunds;
    private final PurchaseRefundUseCase refundQueries;
    private final Clock clock;

    public PurchaseQueryService(PurchasePersistencePort purchases, CollectionPersistencePort collections,
            CollectionVersionPersistencePort versions, RefundRecordUseCase refunds,
            PurchaseRefundUseCase refundQueries, Clock clock) {
        this.purchases = purchases;
        this.collections = collections;
        this.versions = versions;
        this.refunds = refunds;
        this.refundQueries = refundQueries;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PurchaseHistoryItem> myPurchases(long userId) {
        requireUser(userId);
        return purchases.listOwned(userId).stream().map(this::toItem).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseHistoryItem getPurchase(long userId, long purchaseId) {
        return toItem(owned(userId, purchaseId));
    }

    @Override
    @Transactional(readOnly = true)
    public PurchaseSnapshot snapshot(long userId, long purchaseId) {
        CollectionPurchase purchase = owned(userId, purchaseId);
        requireSnapshotAccess(purchase);
        return toSnapshot(purchase);
    }

    @Override
    @Transactional
    public PurchaseSnapshot openSnapshot(long userId, long purchaseId) {
        requirePurchaseId(userId, purchaseId);
        CollectionPurchase purchase = purchases.findOwnedForUpdate(userId, purchaseId)
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        requireSnapshotAccess(purchase);
        if (purchase.getFirstViewedAt() == null) {
            purchase = purchase.viewed(now());
            purchases.recordFirstView(purchase);
        }
        return toSnapshot(purchase);
    }

    private void requireSnapshotAccess(CollectionPurchase purchase) {
        if (purchase.getStatus() != PurchaseStatus.ACTIVE) {
            throw new BusinessException(PURCHASE_SNAPSHOT_CLOSED);
        }

        refunds.findByPaymentId(purchase.getPaymentId()).map(Refund::getStatus).ifPresent(status -> {
            if (status == RefundStatus.COMPLETED) {
                throw new BusinessException(PURCHASE_SNAPSHOT_CLOSED);
            }
            if (status.blocksOpening()) {
                throw new BusinessException(REFUND_BLOCKED);
            }
        });
        // 구매자는 판매자 정지 · 탈퇴, 컬렉션 삭제 · 무료 전환 뒤에도 산 버전을 계속 봅니다. 관리자 숨김만 막습니다 (#352 후속).
        if (collections.isHiddenById(purchase.getCollectionId())) {
            throw new BusinessException(PURCHASE_SNAPSHOT_HIDDEN);
        }
    }

    private CollectionPurchase owned(long userId, long purchaseId) {
        requirePurchaseId(userId, purchaseId);
        return purchases.findOwned(userId, purchaseId).orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
    }

    private static void requirePurchaseId(long userId, long purchaseId) {
        requireUser(userId);
        if (purchaseId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private PurchaseHistoryItem toItem(CollectionPurchase purchase) {
        UUID publicId = collections.findPublicIdById(purchase.getCollectionId()).orElse(null);
        String title = versions.findById(purchase.getCollectionVersionId())
                .filter(found -> found.collectionId() == purchase.getCollectionId())
                .map(CollectionVersion::title)
                .orElse(null);
        return new PurchaseHistoryItem(purchase.getId(), publicId, title, purchase.getSellerId(), purchase.getAmount(),
                purchase.getFeeRate(), purchase.getFeeAmount(), purchase.getStatus(), purchase.getFirstViewedAt(),
                purchase.getCreatedAt(), refundQueries.describe(purchase));
    }

    private PurchaseSnapshot toSnapshot(CollectionPurchase purchase) {
        CollectionVersion version = versions.findById(purchase.getCollectionVersionId())
                .filter(found -> found.collectionId() == purchase.getCollectionId())
                .orElseThrow(() -> new BusinessException(PURCHASE_NOT_FOUND));
        return new PurchaseSnapshot(purchase.getId(), version.id(), version.versionNo(), version.title(),
                version.description(), purchase.getFirstViewedAt(), version.places().size(),
                purchase.getFirstViewedAt() == null ? List.of() : version.places());
    }

    private static void requireUser(long userId) {
        if (userId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
