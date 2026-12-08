package com.pickong.collection.application.service;

import static com.pickong.collection.domain.CollectionErrorCode.COLLECTION_NOT_FOUND;
import static com.pickong.collection.domain.CollectionErrorCode.INVALID_RATING;
import static com.pickong.collection.domain.CollectionErrorCode.RATING_PAID_ONLY;
import static com.pickong.collection.domain.CollectionErrorCode.RATING_REQUIRES_PURCHASE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.pickong.collection.application.dto.CollectionStats;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionRatingPort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.model.CollectionPurchase;
import com.pickong.common.error.BusinessException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CollectionRatingServiceTest {

    private static final long BUYER = 2L;
    private static final long OWNER = 9L;
    private static final long COLLECTION_ID = 20L;
    private static final UUID PUBLIC_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");

    @Mock CollectionPersistencePort collections;
    @Mock PurchasePersistencePort purchases;
    @Mock CollectionRatingPort ratings;
    @Mock Collection collection;
    @Mock CollectionPurchase purchase;

    private CollectionRatingService service;

    @BeforeEach
    void setUp() {
        service = new CollectionRatingService(collections, purchases, ratings,
                Clock.fixed(Instant.parse("2026-12-08T00:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void rejectsScoresOutsideOneToFiveIntegers() {
        assertCode(INVALID_RATING, () -> service.rate(BUYER, PUBLIC_ID.toString(), null));
        assertCode(INVALID_RATING, () -> service.rate(BUYER, PUBLIC_ID.toString(), new BigDecimal("0")));
        assertCode(INVALID_RATING, () -> service.rate(BUYER, PUBLIC_ID.toString(), new BigDecimal("6")));
        assertCode(INVALID_RATING, () -> service.rate(BUYER, PUBLIC_ID.toString(), new BigDecimal("4.5")));
        verify(collections, never()).findActiveForUpdate(PUBLIC_ID);
    }

    @Test
    void savesAScoreForAnActiveBuyerAndReturnsTheAggregate() {
        paidCollection(false);
        given(purchases.findActiveForUpdate(BUYER, COLLECTION_ID)).willReturn(Optional.of(purchase));
        given(ratings.stats(COLLECTION_ID)).willReturn(new CollectionStats(new BigDecimal("4.0"), 1, 2));

        var result = service.rate(BUYER, PUBLIC_ID.toString(), new BigDecimal("4.0"));

        assertThat(result.score()).isEqualTo(4);
        assertThat(result.stats().ratingAverage()).isEqualByComparingTo("4.0");
        assertThat(result.stats().salesCount()).isEqualTo(2);
        verify(ratings).save(eq(COLLECTION_ID), eq(BUYER), eq(4), any(OffsetDateTime.class));
    }

    @Test
    void hidesAHiddenCollectionFromSomeoneWhoDidNotBuyIt() {
        paidCollection(true);
        given(purchases.findActiveForUpdate(BUYER, COLLECTION_ID)).willReturn(Optional.empty());
        assertCode(COLLECTION_NOT_FOUND, () -> service.rate(BUYER, PUBLIC_ID.toString(), BigDecimal.ONE));
        verify(ratings, never()).save(anyLong(), anyLong(), anyInt(), any());
    }

    @Test
    void rejectsAVisibleCollectionWithoutAnActivePurchase() {
        paidCollection(false);
        given(purchases.findActiveForUpdate(BUYER, COLLECTION_ID)).willReturn(Optional.empty());
        assertCode(RATING_REQUIRES_PURCHASE, () -> service.rate(BUYER, PUBLIC_ID.toString(), BigDecimal.ONE));
    }

    @Test
    void rejectsAFreeCollection() {
        given(collections.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));
        given(collection.getId()).willReturn(COLLECTION_ID);
        given(collection.getPrice()).willReturn(null);
        given(collection.getHiddenAt()).willReturn(null);
        given(purchases.findActiveForUpdate(BUYER, COLLECTION_ID)).willReturn(Optional.empty());
        assertCode(RATING_PAID_ONLY, () -> service.rate(BUYER, PUBLIC_ID.toString(), BigDecimal.ONE));
    }

    @Test
    void rejectsTheOwnerBecauseTheyCannotBuyTheirOwnCollection() {
        paidCollection(false);
        given(purchases.findActiveForUpdate(OWNER, COLLECTION_ID)).willReturn(Optional.empty());
        assertCode(RATING_REQUIRES_PURCHASE, () -> service.rate(OWNER, PUBLIC_ID.toString(), new BigDecimal("5")));
    }

    private void paidCollection(boolean hidden) {
        given(collections.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));
        given(collection.getId()).willReturn(COLLECTION_ID);
        lenient().when(collection.getOwnerId()).thenReturn(OWNER);
        lenient().when(collection.getPrice()).thenReturn(1500);
        lenient().when(collection.getHiddenAt()).thenReturn(hidden ? OffsetDateTime.parse("2026-12-01T00:00:00Z") : null);
    }

    private static void assertCode(com.pickong.collection.domain.CollectionErrorCode code, Runnable action) {
        assertThatThrownBy(action::run).isInstanceOf(BusinessException.class).extracting("errorCode").isEqualTo(code);
    }
}
