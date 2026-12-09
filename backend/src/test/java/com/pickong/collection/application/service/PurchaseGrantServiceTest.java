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
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.collection.application.dto.GrantPurchaseCommand;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase.Preparation;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionRatingPort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.dto.SellerEligibility;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.creator.domain.vo.CreatorStatus;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.math.BigDecimal;
import java.time.Clock;
import org.springframework.context.ApplicationEventPublisher;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class PurchaseGrantServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-04T10:00:00Z");
    private static final long BUYER = 2L;
    private static final long SELLER = 9L;
    private static final long COLLECTION = 20L;
    private static final long PAYMENT = 30L;
    private static final UUID PUBLIC_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock PurchasePersistencePort purchases;
    @Mock CollectionPersistencePort collections;
    @Mock CollectionVersionService versions;
    @Mock SellerQueryUseCase sellers;
    @Mock UserStatusUseCase users;
    @Mock Collection collection;

    @Mock ApplicationEventPublisher events;
    @Mock CollectionRatingPort ratings;

    private PurchaseGrantService service;

    @BeforeEach
    void setUp() {
        service = new PurchaseGrantService(purchases, collections, versions, sellers, users,
                Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC), events, ratings);
    }

    @Test
    void resolvesThePublicCollectionIdAndRejectsANumericId() {
        given(collections.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));
        given(collection.getId()).willReturn(COLLECTION);
        given(collections.findPublicIdById(COLLECTION)).willReturn(Optional.of(PUBLIC_ID));

        assertThat(service.resolveTarget(PUBLIC_ID.toString())).isEqualTo(COLLECTION);
        assertThat(service.presentTarget(COLLECTION)).isEqualTo(PUBLIC_ID.toString());
        assertThatThrownBy(() -> service.resolveTarget("20"))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
    }

    @Test
    void preparesTheCurrentPriceAndTitleWithoutGrantingAPurchase() {
        saleReady(new BigDecimal("0.10"), true);
        given(collection.getTitle()).willReturn("Collection");

        assertThat(service.prepare(BUYER, COLLECTION)).isEqualTo(new Preparation(1500, "Collection"));

        InOrder order = inOrder(users, sellers, collections, purchases);
        order.verify(users).isActiveForUpdate(BUYER);
        order.verify(sellers).lockEligibility(SELLER);
        order.verify(collections).findActiveByIdForUpdate(COLLECTION);
        order.verify(purchases).existsActive(BUYER, COLLECTION);
        verifyNoInteractions(versions);
        verify(purchases, never()).insert(any());
    }

    @Test
    void grantsAnActivePurchaseWithVersionAndHalfUpFee() {
        saleReady(new BigDecimal("0.333"), true);
        given(versions.createOrReuse(SELLER, PUBLIC_ID)).willReturn(77L);
        given(purchases.insert(any())).willAnswer(invocation -> invocation.getArgument(0));

        CollectionPurchase granted = service.grant(command(1500));

        ArgumentCaptor<CollectionPurchase> saved = ArgumentCaptor.forClass(CollectionPurchase.class);
        verify(purchases).insert(saved.capture());
        assertThat(saved.getValue().getCollectionVersionId()).isEqualTo(77L);
        assertThat(saved.getValue().getFeeRate()).isEqualByComparingTo("0.333");
        assertThat(saved.getValue().getFeeAmount()).isEqualTo(500);
        assertThat(saved.getValue().getSellerId()).isEqualTo(SELLER);
        assertThat(saved.getValue().getStatus()).isEqualTo(PurchaseStatus.ACTIVE);
        assertThat(saved.getValue().getAmount()).isEqualTo(1500);
        assertThat(granted.getUserId()).isEqualTo(BUYER);
        InOrder order = inOrder(users, sellers, collections);
        order.verify(users).isActiveForUpdate(BUYER);
        order.verify(sellers).lockEligibility(SELLER);
        order.verify(collections).findActiveByIdForUpdate(COLLECTION);
    }

    @Test
    void locksTheSellerBeforeTheBuyerWhenTheSellerIdIsSmaller() {
        saleReady(new BigDecimal("0.10"), true);
        given(collection.getOwnerId()).willReturn(1L);
        given(collection.isOwnedBy(1L)).willReturn(true);
        given(versions.createOrReuse(1L, PUBLIC_ID)).willReturn(77L);
        given(purchases.insert(any())).willAnswer(invocation -> invocation.getArgument(0));
        given(sellers.lockEligibility(1L)).willReturn(eligible(new BigDecimal("0.10"), true));

        service.grant(command(1500));

        InOrder order = inOrder(users, sellers);
        order.verify(sellers).lockEligibility(1L);
        order.verify(users).isActiveForUpdate(BUYER);
    }

    @Test
    void returnsTheExistingPurchaseForTheSamePayment() {
        CollectionPurchase existing = CollectionPurchase.grant(COLLECTION, BUYER, SELLER, PAYMENT, 77L, 1500,
                new BigDecimal("0.10"), 150, NOW);
        given(purchases.findByPaymentId(PAYMENT)).willReturn(Optional.of(existing));

        assertThat(service.grant(command(1500))).isSameAs(existing);
        verify(collections, never()).findActiveById(any(Long.class));
        verify(purchases, never()).insert(any());
    }

    @Test
    void rejectsAMissingFeeRate() {
        saleReady(null, true);
        assertCode(CREATOR_FEE_RATE_UNAVAILABLE, () -> service.prepare(BUYER, COLLECTION));
        assertCode(CREATOR_FEE_RATE_UNAVAILABLE, () -> service.grant(command(1500)));
        verify(versions, never()).createOrReuse(any(Long.class), any());
    }

    @Test
    void rejectsASellerWhoCannotSell() {
        saleReady(new BigDecimal("0.10"), false);
        assertCode(CREATOR_SELLING_NOT_ALLOWED, () -> service.prepare(BUYER, COLLECTION));
        assertCode(CREATOR_SELLING_NOT_ALLOWED, () -> service.grant(command(1500)));
    }

    @Test
    void rejectsACollectionThatIsNotOnSale() {
        saleReady(new BigDecimal("0.10"), true);
        given(collection.isSaleEnabled()).willReturn(false);
        assertCode(COLLECTION_NOT_ON_SALE, () -> service.prepare(BUYER, COLLECTION));
        assertCode(COLLECTION_NOT_ON_SALE, () -> service.grant(command(1500)));
    }

    @Test
    void rechecksAvailabilityWhenACollectionBecomesPrivateAfterPreparation() {
        saleReady(new BigDecimal("0.10"), true);
        given(collection.getVisibility()).willReturn(Visibility.PUBLIC, Visibility.PRIVATE);

        assertThat(service.prepare(BUYER, COLLECTION).amount()).isEqualTo(1500);
        assertCode(COLLECTION_NOT_ON_SALE, () -> service.grant(command(1500)));
        verifyNoInteractions(versions);
        verify(purchases, never()).insert(any());
    }

    @Test
    void rejectsAPriceThatDoesNotMatchThePayment() {
        saleReady(new BigDecimal("0.10"), true);
        given(collection.getPrice()).willReturn(1900);
        assertCode(COLLECTION_PRICE_MISMATCH, () -> service.grant(command(1500)));
    }

    @Test
    void rejectsASelfPurchase() {
        given(purchases.findByPaymentId(PAYMENT)).willReturn(Optional.empty());
        given(collections.findActiveById(COLLECTION)).willReturn(Optional.of(collection));
        given(collection.getOwnerId()).willReturn(BUYER);
        assertCode(SELF_COLLECTION_PURCHASE, () -> service.prepare(BUYER, COLLECTION));
        assertCode(SELF_COLLECTION_PURCHASE, () -> service.grant(command(1500)));
        verify(users, never()).isActiveForUpdate(any(Long.class));
    }

    @Test
    void rejectsAnInactiveBuyer() {
        given(purchases.findByPaymentId(PAYMENT)).willReturn(Optional.empty());
        given(collections.findActiveById(COLLECTION)).willReturn(Optional.of(collection));
        given(collection.getOwnerId()).willReturn(SELLER);
        given(users.isActiveForUpdate(BUYER)).willReturn(false);
        assertCode(BUYER_NOT_ACTIVE, () -> service.grant(command(1500)));
    }

    @Test
    void rejectsAMissingCollection() {
        given(purchases.findByPaymentId(PAYMENT)).willReturn(Optional.empty());
        given(collections.findActiveById(COLLECTION)).willReturn(Optional.empty());
        assertCode(COLLECTION_NOT_FOUND, () -> service.grant(command(1500)));
    }

    @Test
    void rejectsAnotherActivePurchase() {
        saleReady(new BigDecimal("0.10"), true);
        given(purchases.existsActive(BUYER, COLLECTION)).willReturn(true);
        assertCode(ALREADY_PURCHASED, () -> service.prepare(BUYER, COLLECTION));
        assertCode(ALREADY_PURCHASED, () -> service.grant(command(1500)));
        verify(versions, never()).createOrReuse(any(Long.class), any());
    }

    @Test
    void turnsAUniqueConflictIntoAnAlreadyPurchasedError() {
        saleReady(new BigDecimal("0.10"), true);
        given(versions.createOrReuse(SELLER, PUBLIC_ID)).willReturn(77L);
        given(purchases.insert(any())).willThrow(new DataIntegrityViolationException("duplicate"));
        assertCode(ALREADY_PURCHASED, () -> service.grant(command(1500)));
    }

    @Test
    void marksAnActivePurchaseRefundedWithoutChangingTheSnapshot() {
        CollectionPurchase active = CollectionPurchase.grant(COLLECTION, BUYER, SELLER, PAYMENT, 77L, 1500,
                new BigDecimal("0.333"), 500, NOW);
        given(purchases.findByPaymentIdForUpdate(PAYMENT)).willReturn(Optional.of(active));
        given(purchases.refund(active, OffsetDateTime.parse("2026-12-04T12:00:00Z"))).willReturn(active.refund(
                OffsetDateTime.parse("2026-12-04T12:00:00Z")));

        CollectionPurchase refunded = service.refundByPayment(PAYMENT);

        assertThat(refunded.getStatus()).isEqualTo(PurchaseStatus.REFUNDED);
        assertThat(refunded.getFeeAmount()).isEqualTo(500);
        assertThat(refunded.getCollectionVersionId()).isEqualTo(77L);
        verify(ratings).delete(COLLECTION, BUYER);
    }

    @Test
    void repeatsARefundWithoutWritingAgain() {
        CollectionPurchase refunded = CollectionPurchase.grant(COLLECTION, BUYER, SELLER, PAYMENT, 77L, 1500,
                new BigDecimal("0.10"), 150, NOW).refund(NOW);
        given(purchases.findByPaymentIdForUpdate(PAYMENT)).willReturn(Optional.of(refunded));

        assertThat(service.refundByPayment(PAYMENT)).isSameAs(refunded);
        verify(purchases, never()).refund(any(), any());
        verify(ratings, never()).delete(anyLong(), anyLong());
    }

    @Test
    void reportsAMissingPurchaseOnRefund() {
        given(purchases.findByPaymentIdForUpdate(PAYMENT)).willReturn(Optional.empty());
        assertCode(PURCHASE_NOT_FOUND, () -> service.refundByPayment(PAYMENT));
        verify(ratings, never()).delete(anyLong(), anyLong());
    }

    private void saleReady(BigDecimal feeRate, boolean canSell) {
        lenient().when(purchases.findByPaymentId(PAYMENT)).thenReturn(Optional.empty());
        lenient().when(collections.findActiveById(COLLECTION)).thenReturn(Optional.of(collection));
        lenient().when(collections.findActiveByIdForUpdate(COLLECTION)).thenReturn(Optional.of(collection));
        lenient().when(collection.getOwnerId()).thenReturn(SELLER);
        lenient().when(collection.getId()).thenReturn(COLLECTION);
        lenient().when(collection.getPublicId()).thenReturn(PUBLIC_ID);
        lenient().when(collection.isOwnedBy(SELLER)).thenReturn(true);
        lenient().when(collection.isHidden()).thenReturn(false);
        lenient().when(collection.isSaleEnabled()).thenReturn(true);
        lenient().when(collection.getPrice()).thenReturn(1500);
        lenient().when(collection.getVisibility()).thenReturn(Visibility.PUBLIC);
        lenient().when(users.isActiveForUpdate(BUYER)).thenReturn(true);
        lenient().when(sellers.lockEligibility(SELLER)).thenReturn(eligible(feeRate, canSell));
        lenient().when(purchases.existsActive(BUYER, COLLECTION)).thenReturn(false);
    }

    private static SellerEligibility eligible(BigDecimal feeRate, boolean canSell) {
        return new SellerEligibility(canSell, canSell ? CreatorStatus.APPROVED : CreatorStatus.SUSPENDED, 4L, 8L, feeRate);
    }

    private static GrantPurchaseCommand command(int amount) {
        return new GrantPurchaseCommand(PAYMENT, BUYER, COLLECTION, amount, NOW);
    }

    private static void assertCode(com.pickong.collection.domain.CollectionErrorCode code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(code);
    }
}
