package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.collection.application.dto.CollectionDetailResult;
import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPlaceItem;
import com.pickong.collection.application.dto.CollectionStats;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.dto.CollectionPreview;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.application.port.out.CollectionRatingPort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.creator.application.dto.SellerEligibility;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.creator.domain.vo.CreatorStatus;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserQueryUseCase;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 컬렉션 상세 (#286): 볼 수 없으면 404, 유료 미리보기는 앞 2곳 + 잠긴 수 */
@ExtendWith(MockitoExtension.class)
class CollectionDetailServiceTest {

    private static final long OWNER_ID = 7L;
    private static final long VIEWER_ID = 8L;
    private static final long COLLECTION_ID = 100L;
    private static final UUID PUBLIC_ID = UUID.randomUUID();
    private static final UserSummary OWNER = new UserSummary(OWNER_ID, UUID.randomUUID(), "seoyeon", "서연", null);

    @Mock
    UserQueryUseCase userQueryUseCase;

    @Mock
    RelationQueryUseCase relationQueryUseCase;

    @Mock
    CollectionQueryPort collectionQueryPort;

    @Mock
    PurchasePersistencePort purchases;

    @Mock
    CollectionRatingPort ratings;

    @Mock
    UserStatusUseCase userStatusUseCase;

    @Mock
    SellerQueryUseCase sellers;

    @InjectMocks
    CollectionQueryService service;

    private static CollectionDetailSource source(Visibility visibility, boolean hidden, Integer price) {
        return new CollectionDetailSource(COLLECTION_ID, hidden, OWNER, new CollectionSummary(PUBLIC_ID, "성수 카페", null,
                null, visibility, "GREEN", 5, price, true, null, price == null ? CollectionSaleStatus.FREE : CollectionSaleStatus.PAUSED, CollectionStats.none()));
    }

    private static List<CollectionPlaceItem> places(int count) {
        return IntStream.range(0, count)
                .mapToObj(i -> new CollectionPlaceItem(UUID.randomUUID(), "장소" + i, null, null, 37.5, 127.0, "CAFE",
                        false, Visibility.PUBLIC, null, null, false))
                .toList();
    }

    private void stubDetail(CollectionDetailSource source, Long viewerId, ViewerRelation relation) {
        given(collectionQueryPort.findDetail(PUBLIC_ID, viewerId)).willReturn(Optional.of(source));
        given(relationQueryUseCase.relationOf(viewerId, OWNER_ID)).willReturn(relation);
    }

    @Test
    @DisplayName("형식이 틀린 id는 조회하지 않고 404 COLLECTION_NOT_FOUND")
    void malformedIdIsNotFound() {
        assertThatThrownBy(() -> service.getDetail(VIEWER_ID, "not-a-uuid"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
        assertThatThrownBy(() -> service.getDetail(VIEWER_ID, null))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
        verifyNoInteractions(collectionQueryPort, relationQueryUseCase);
    }

    @Test
    @DisplayName("없거나 삭제된 컬렉션(조회 결과 없음)은 404")
    void missingIsNotFound() {
        given(collectionQueryPort.findDetail(PUBLIC_ID, VIEWER_ID)).willReturn(Optional.empty());

        assertThatThrownBy(() -> service.getDetail(VIEWER_ID, PUBLIC_ID.toString()))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
    }

    @Test
    @DisplayName("볼 수 없으면(비공개 · 남) 404이고 장소는 읽지 않는다")
    void invisibleIsNotFound() {
        stubDetail(source(Visibility.PRIVATE, false, null), VIEWER_ID, ViewerRelation.OTHER);

        assertThatThrownBy(() -> service.getDetail(VIEWER_ID, PUBLIC_ID.toString()))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
        verify(collectionQueryPort, never()).findPlaces(anyLong(), any());
        verify(collectionQueryPort, never()).findPreview(anyLong(), any());
    }

    @Test
    @DisplayName("관리자 숨김은 남에게 404, 소유자에게는 그대로 보인다")
    void hiddenOnlyForOwner() {
        stubDetail(source(Visibility.PUBLIC, true, null), VIEWER_ID, ViewerRelation.FOLLOWER);
        assertThatThrownBy(() -> service.getDetail(VIEWER_ID, PUBLIC_ID.toString()))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);

        stubDetail(source(Visibility.PUBLIC, true, null), OWNER_ID, ViewerRelation.OWNER);
        given(collectionQueryPort.findPlaces(COLLECTION_ID, OWNER_ID)).willReturn(places(1));
        assertThat(service.getDetail(OWNER_ID, PUBLIC_ID.toString()).places()).hasSize(1);
    }

    @Test
    @DisplayName("소유자: 비공개 · 유료여도 장소 전체, mine=true, 잠긴 장소 0")
    void ownerSeesAll() {
        stubDetail(source(Visibility.PRIVATE, false, 3000), OWNER_ID, ViewerRelation.OWNER);
        given(collectionQueryPort.findPlaces(COLLECTION_ID, OWNER_ID)).willReturn(places(5));

        CollectionDetailResult result = service.getDetail(OWNER_ID, PUBLIC_ID.toString());

        assertThat(result.mine()).isTrue();
        assertThat(result.owner()).isEqualTo(OWNER);
        assertThat(result.places()).hasSize(5);
        assertThat(result.lockedPlaceCount()).isZero();
    }

    @Test
    @DisplayName("유료 · 남: 앞 2곳만 보여 주고 나머지 수를 잠긴 장소로 알려 준다 (순서 유지)")
    void paidPreview() {
        List<CollectionPlaceItem> all = places(5);
        stubDetail(source(Visibility.PUBLIC, false, 3000), VIEWER_ID, ViewerRelation.OTHER);
        given(collectionQueryPort.findPreview(COLLECTION_ID, VIEWER_ID))
                .willReturn(new CollectionPreview(List.of(all.get(0), all.get(1)), 3));

        CollectionDetailResult result = service.getDetail(VIEWER_ID, PUBLIC_ID.toString());

        assertThat(result.mine()).isFalse();
        assertThat(result.places()).containsExactly(all.get(0), all.get(1));
        assertThat(result.lockedPlaceCount()).isEqualTo(3);
        assertThat(result.activePurchaseId()).isNull();
        verify(collectionQueryPort, never()).findPlaces(anyLong(), any());
    }

    @Test
    @DisplayName("유료 · 남인데 장소가 2곳 이하면 모두 보이고 잠긴 장소는 0")
    void paidPreviewWithFewPlaces() {
        stubDetail(source(Visibility.PUBLIC, false, 3000), VIEWER_ID, ViewerRelation.OTHER);
        given(collectionQueryPort.findPreview(COLLECTION_ID, VIEWER_ID))
                .willReturn(new CollectionPreview(places(1), 0));

        CollectionDetailResult result = service.getDetail(VIEWER_ID, PUBLIC_ID.toString());

        assertThat(result.places()).hasSize(1);
        assertThat(result.lockedPlaceCount()).isZero();
    }

    @Test
    @DisplayName("비로그인(null): 관계를 null로 물어 ANONYMOUS면 전체 공개 무료 컬렉션은 전부 본다")
    void anonymousSeesPublic() {
        stubDetail(source(Visibility.PUBLIC, false, null), null, ViewerRelation.ANONYMOUS);
        given(collectionQueryPort.findPlaces(COLLECTION_ID, null)).willReturn(places(3));

        CollectionDetailResult result = service.getDetail(null, PUBLIC_ID.toString());

        assertThat(result.mine()).isFalse();
        assertThat(result.places()).hasSize(3);
        assertThat(result.lockedPlaceCount()).isZero();
        assertThat(result.activePurchaseId()).isNull();
        verify(purchases, never()).findActivePurchaseId(anyLong(), anyLong());
    }

    @Test
    @DisplayName("비로그인은 팔로워 공개 컬렉션을 볼 수 없다 (404)")
    void anonymousCannotSeeFollowersOnly() {
        stubDetail(source(Visibility.FOLLOWERS, false, null), null, ViewerRelation.ANONYMOUS);

        assertThatThrownBy(() -> service.getDetail(null, PUBLIC_ID.toString()))
                .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
    }

    @Test
    @DisplayName("ACTIVE 구매만 구매 ID를 붙이고 미리보기는 유지한다")
    void activePurchaseIsAttachedWithoutOpeningTheLiveCollection() {
        stubDetail(source(Visibility.PUBLIC, false, 3000), VIEWER_ID, ViewerRelation.OTHER);
        given(collectionQueryPort.findPreview(COLLECTION_ID, VIEWER_ID))
                .willReturn(new CollectionPreview(places(2), 1));
        given(purchases.findActivePurchaseId(VIEWER_ID, COLLECTION_ID)).willReturn(Optional.of(44L));
        given(ratings.findScore(COLLECTION_ID, VIEWER_ID)).willReturn(Optional.of(4));

        CollectionDetailResult result = service.getDetail(VIEWER_ID, PUBLIC_ID.toString());

        assertThat(result.activePurchaseId()).isEqualTo(44L);
        assertThat(result.myRating()).isEqualTo(4);
        assertThat(result.places()).hasSize(2);
        assertThat(result.lockedPlaceCount()).isEqualTo(1);
        assertThat(result.canPurchase()).isFalse();
        verify(collectionQueryPort, never()).findPlaces(anyLong(), any());
        verify(sellers, never()).readEligibility(anyLong());
    }

    @Test
    @DisplayName("판매 중이고 수수료가 있는 판매자의 컬렉션은 다른 활성 회원이 구매할 수 있다")
    void eligibleBuyerCanPurchase() {
        stubDetail(onSale(500), VIEWER_ID, ViewerRelation.OTHER);
        given(collectionQueryPort.findPreview(COLLECTION_ID, VIEWER_ID))
                .willReturn(new CollectionPreview(places(2), 1));
        given(userStatusUseCase.isActive(VIEWER_ID)).willReturn(true);
        given(sellers.readEligibility(OWNER_ID)).willReturn(seller(CreatorStatus.APPROVED, new java.math.BigDecimal("0.10")));

        CollectionDetailResult result = service.getDetail(VIEWER_ID, PUBLIC_ID.toString());

        assertThat(result.canPurchase()).isTrue();
        assertThat(result.activePurchaseId()).isNull();
    }

    @Test
    @DisplayName("소유자, 비활성 구매자, 수수료 없는 판매자는 구매할 수 없다")
    void purchaseStaysClosedForOwnerInactiveBuyerAndMissingFee() {
        stubDetail(onSale(500), OWNER_ID, ViewerRelation.OWNER);
        given(collectionQueryPort.findPlaces(COLLECTION_ID, OWNER_ID)).willReturn(places(3));
        assertThat(service.getDetail(OWNER_ID, PUBLIC_ID.toString()).canPurchase()).isFalse();
        verify(sellers, never()).readEligibility(anyLong());

        stubDetail(onSale(500), VIEWER_ID, ViewerRelation.OTHER);
        given(collectionQueryPort.findPreview(COLLECTION_ID, VIEWER_ID))
                .willReturn(new CollectionPreview(places(2), 1));
        given(userStatusUseCase.isActive(VIEWER_ID)).willReturn(false);
        assertThat(service.getDetail(VIEWER_ID, PUBLIC_ID.toString()).canPurchase()).isFalse();

        given(userStatusUseCase.isActive(VIEWER_ID)).willReturn(true);
        given(sellers.readEligibility(OWNER_ID)).willReturn(seller(CreatorStatus.APPROVED, null));
        assertThat(service.getDetail(VIEWER_ID, PUBLIC_ID.toString()).canPurchase()).isFalse();

        given(sellers.readEligibility(OWNER_ID)).willReturn(seller(CreatorStatus.SUSPENDED, new java.math.BigDecimal("0.10")));
        assertThat(service.getDetail(VIEWER_ID, PUBLIC_ID.toString()).canPurchase()).isFalse();

        stubDetail(onSale(150), VIEWER_ID, ViewerRelation.OTHER);
        given(sellers.readEligibility(OWNER_ID)).willReturn(seller(CreatorStatus.APPROVED, new java.math.BigDecimal("0.10")));
        assertThat(service.getDetail(VIEWER_ID, PUBLIC_ID.toString()).canPurchase()).isFalse();
    }

    private static CollectionDetailSource onSale(int price) {
        return new CollectionDetailSource(COLLECTION_ID, false, OWNER, new CollectionSummary(PUBLIC_ID, "성수 카페", null,
                null, Visibility.PUBLIC, "GREEN", 3, price, true, null, CollectionSaleStatus.ON_SALE, CollectionStats.none()));
    }

    private static SellerEligibility seller(CreatorStatus status, java.math.BigDecimal feeRate) {
        return new SellerEligibility(true, status, 1L, feeRate == null ? null : 1L, feeRate);
    }
}
