package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionDetailResult;
import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPreview;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.dto.UserCollectionsResult;
import com.pickong.collection.application.policy.PurchaseAvailability;
import com.pickong.collection.application.port.in.CollectionQueryUseCase;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.application.port.out.CollectionRatingPort;
import com.pickong.collection.application.port.out.PurchasePersistencePort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.policy.CollectionAccessPolicy;
import com.pickong.collection.domain.policy.CollectionAccessPolicy.AccessLevel;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.creator.application.dto.SellerEligibility;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserQueryUseCase;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import org.springframework.transaction.annotation.Isolation;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 컬렉션 조회. 어떤 공개 범위를 보여 줄지는 Visibility.allows(관계)가 정합니다. */
@Service
@Transactional(readOnly = true)
public class CollectionQueryService implements CollectionQueryUseCase {

    private final UserQueryUseCase userQueryUseCase;
    // 보는 사람과 주인의 관계 (팔로워 · 차단, collection → social, blueprint 6.2)
    private final RelationQueryUseCase relationQueryUseCase;
    private final CollectionQueryPort collectionQueryPort;
    private final PurchasePersistencePort purchases;
    private final CollectionRatingPort ratings;
    private final UserStatusUseCase userStatusUseCase;
    private final SellerQueryUseCase sellers;

    public CollectionQueryService(UserQueryUseCase userQueryUseCase, RelationQueryUseCase relationQueryUseCase,
            CollectionQueryPort collectionQueryPort, PurchasePersistencePort purchases, CollectionRatingPort ratings,
            UserStatusUseCase userStatusUseCase, SellerQueryUseCase sellers) {
        this.userQueryUseCase = userQueryUseCase;
        this.relationQueryUseCase = relationQueryUseCase;
        this.collectionQueryPort = collectionQueryPort;
        this.purchases = purchases;
        this.ratings = ratings;
        this.userStatusUseCase = userStatusUseCase;
        this.sellers = sellers;
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CollectionDetailResult getDetail(Long viewerId, String collectionId) {
        // 1. 삭제되지 않았고 소유자가 정상 회원인 컬렉션 (형식이 틀린 id · 없음 → 404)
        CollectionDetailSource source = collectionQueryPort.findDetail(CollectionInputs.publicId(collectionId), viewerId)
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
        UserSummary owner = source.owner();
        // 2. 관계 → 어디까지 보여 줄지. 볼 수 없으면 있다는 사실도 숨김(404)
        ViewerRelation relation = relationQueryUseCase.relationOf(viewerId, owner.id());
        AccessLevel access = CollectionAccessPolicy.decide(source.visibility(), relation, source.hidden(),
                source.price());
        if (access == AccessLevel.NONE) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND);
        }
        Long purchaseId = activePurchaseId(viewerId, source.id());
        boolean ownerView = relation == ViewerRelation.OWNER;
        boolean canPurchase = canPurchase(viewerId, ownerView, purchaseId != null, source);
        Integer myRating = myRating(viewerId, source.id(), purchaseId);
        if (access == AccessLevel.PREVIEW) {
            CollectionPreview preview = collectionQueryPort.findPreview(source.id(), viewerId);
            return new CollectionDetailResult(owner, false, source.summary().withPreview(preview),
                    preview.places(), preview.lockedPlaceCount(), purchaseId, canPurchase, myRating);
        }
        return new CollectionDetailResult(owner, ownerView, source.summary(),
                collectionQueryPort.findPlaces(source.id(), viewerId), 0, purchaseId, canPurchase, myRating);
    }

    /** 활성 구매가 있을 때만 내 점수를 붙임. 환불되면 행이 없어 null */
    private Integer myRating(Long viewerId, long collectionId, Long purchaseId) {
        if (viewerId == null || viewerId <= 0 || purchaseId == null) {
            return null;
        }
        return ratings.findScore(collectionId, viewerId).orElse(null);
    }

    /** 판매 중이어도 비로그인, 소유자, 기존 구매자, 수수료가 없는 판매자는 구매할 수 없습니다. */
    private boolean canPurchase(Long viewerId, boolean owner, boolean alreadyPurchased, CollectionDetailSource source) {
        CollectionSummary collection = source.summary();
        boolean buyerActive = viewerId != null && viewerId > 0 && userStatusUseCase.isActive(viewerId);
        SellerEligibility seller = null;
        if (buyerActive && !owner && !alreadyPurchased && !source.hidden()
                && collection.saleStatus() == CollectionSaleStatus.ON_SALE) {
            seller = sellers.readEligibility(source.owner().id());
        }
        return PurchaseAvailability.canPurchase(viewerId, owner, alreadyPurchased, buyerActive, collection,
                source.hidden(), seller);
    }

    /** 비로그인 조회는 구매 테이블을 보지 않습니다. ACTIVE가 아니면 구매 ID를 내려주지 않습니다. */
    private Long activePurchaseId(Long viewerId, long collectionId) {
        if (viewerId == null || viewerId <= 0) {
            return null;
        }
        return purchases.findActivePurchaseId(viewerId, collectionId).orElse(null);
    }

    @Override
    public UserCollectionsResult myCollections(Long userId) {
        // 본인은 모든 공개 범위 (관계 OWNER와 같음). 표지도 본인 기준으로 고름
        Set<Visibility> all = EnumSet.allOf(Visibility.class);
        return new UserCollectionsResult(CollectionOwners.me(userQueryUseCase, userId), true,
                collectionQueryPort.findByOwner(userId, all, userId));
    }

    @Override
    public UserCollectionsResult collectionsOf(Long viewerId, String username) {
        UserSummary owner = userQueryUseCase.getActiveByUsername(username);
        boolean mine = owner.id().equals(viewerId);
        // 1. 관계 판정: 본인 OWNER, 팔로우 중 FOLLOWER, 둘 중 누구든 차단했으면 BLOCKED (게시물과 같은 기준, #179)
        ViewerRelation relation = relationQueryUseCase.relationOf(viewerId, owner.id());
        Set<Visibility> visible = Arrays.stream(Visibility.values())
                .filter(v -> v.allows(relation))
                .collect(Collectors.toUnmodifiableSet());
        // 2. 볼 수 있는 공개 범위가 없으면(차단) 오류 없이 빈 목록. 프로필 게시물 탭과 같음
        //    빈 목록으로 SQL을 부르면 IN ()이 되어 오류라서 여기서 끝냄
        if (visible.isEmpty()) {
            return new UserCollectionsResult(owner, mine, List.of());
        }
        return new UserCollectionsResult(owner, mine, collectionQueryPort.findByOwner(owner.id(), visible, viewerId));
    }
}
