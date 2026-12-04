package com.pickong.collection.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.PURCHASE_SNAPSHOT_CLOSED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.collection.domain.vo.PurchaseStatus;
import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.BusinessException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PurchaseQueryServiceTest {

    private static final OffsetDateTime BOUGHT = OffsetDateTime.parse("2026-12-04T10:00:00Z");
    private static final long BUYER = 2L;
    private static final long OTHER = 3L;
    private static final UUID PUBLIC_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock PurchasePersistencePort purchases;
    @Mock CollectionPersistencePort collections;
    @Mock CollectionVersionPersistencePort versions;
    @Mock Collection collection;

    private PurchaseQueryService service;

    @BeforeEach
    void setUp() {
        service = new PurchaseQueryService(purchases, collections, versions,
                Clock.fixed(Instant.parse("2026-12-04T12:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void listsAndReadsOnlyTheBuyersPurchase() {
        CollectionPurchase purchase = active(null);
        given(purchases.listOwned(BUYER)).willReturn(List.of(purchase));
        given(purchases.findOwned(BUYER, 1L)).willReturn(Optional.of(purchase));
        given(purchases.findOwned(OTHER, 1L)).willReturn(Optional.empty());
        given(collections.findActiveById(20L)).willReturn(Optional.of(collection));
        given(collection.getPublicId()).willReturn(PUBLIC_ID);

        assertThat(service.myPurchases(BUYER)).singleElement()
                .extracting(item -> item.collectionPublicId()).isEqualTo(PUBLIC_ID);
        assertThat(service.getPurchase(BUYER, 1L).id()).isEqualTo(1L);
        assertThatThrownBy(() -> service.getPurchase(OTHER, 1L)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(PURCHASE_NOT_FOUND);
    }

    @Test
    void readsAnActiveSnapshotWithoutWriting() {
        given(purchases.findOwned(BUYER, 1L)).willReturn(Optional.of(active(null)));
        given(versions.findById(77L)).willReturn(Optional.of(version()));

        var snapshot = service.snapshot(BUYER, 1L);

        assertThat(snapshot.versionId()).isEqualTo(77L);
        assertThat(snapshot.places()).hasSize(1);
        assertThat(snapshot.firstViewedAt()).isNull();
        verify(purchases, never()).markFirstViewedIfAbsent(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void recordsTheFirstOpenAndKeepsItOnTheNextOpen() {
        OffsetDateTime opened = OffsetDateTime.parse("2026-12-04T12:00:00Z");
        given(purchases.findOwned(BUYER, 1L)).willReturn(Optional.of(active(null)), Optional.of(active(opened)),
                Optional.of(active(opened)), Optional.of(active(opened)));
        given(versions.findById(77L)).willReturn(Optional.of(version()));
        given(purchases.markFirstViewedIfAbsent(1L, BUYER, opened)).willReturn(true, false);

        assertThat(service.openSnapshot(BUYER, 1L).firstViewedAt()).isEqualTo(opened);
        assertThat(service.openSnapshot(BUYER, 1L).firstViewedAt()).isEqualTo(opened);
    }

    @Test
    void hidesARefundedSnapshot() {
        CollectionPurchase refunded = active(null).refund(BOUGHT.plusDays(1));
        given(purchases.findOwned(BUYER, 1L)).willReturn(Optional.of(refunded));

        assertThatThrownBy(() -> service.snapshot(BUYER, 1L)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(PURCHASE_SNAPSHOT_CLOSED);
        assertThatThrownBy(() -> service.openSnapshot(BUYER, 1L)).isInstanceOf(BusinessException.class)
                .extracting(error -> ((BusinessException) error).getErrorCode()).isEqualTo(PURCHASE_SNAPSHOT_CLOSED);
        verify(purchases, never()).markFirstViewedIfAbsent(org.mockito.ArgumentMatchers.anyLong(),
                org.mockito.ArgumentMatchers.anyLong(), org.mockito.ArgumentMatchers.any());
    }

    private static CollectionPurchase active(OffsetDateTime viewedAt) {
        return CollectionPurchase.builder()
                .id(1L)
                .collectionId(20L)
                .userId(BUYER)
                .paymentId(30L)
                .collectionVersionId(77L)
                .amount(1500)
                .feeRate(new BigDecimal("0.33"))
                .feeAmount(495)
                .status(PurchaseStatus.ACTIVE)
                .firstViewedAt(viewedAt)
                .createdAt(BOUGHT)
                .updatedAt(viewedAt == null ? BOUGHT : viewedAt)
                .build();
    }

    private static CollectionVersion version() {
        var place = new CollectionVersionPlace(5L, UUID.randomUUID(), 0, "카페", "서울", new GeoPoint(37.5, 127.0),
                "CAFE", null);
        return new CollectionVersion(77L, 20L, 1, "구매 버전", null, PinColor.GREEN, null, (short) 1, new byte[32],
                BOUGHT, List.of(place));
    }
}
