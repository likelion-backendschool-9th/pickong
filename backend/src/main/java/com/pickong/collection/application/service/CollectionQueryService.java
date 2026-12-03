package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionDetailResult;
import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPlaceItem;
import com.pickong.collection.application.dto.UserCollectionsResult;
import com.pickong.collection.application.port.in.CollectionQueryUseCase;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.policy.CollectionAccessPolicy;
import com.pickong.collection.domain.policy.CollectionAccessPolicy.AccessLevel;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 컬렉션 조회. 어떤 공개 범위를 보여 줄지는 Visibility.allows(관계)가 정합니다. */
@Service
@Transactional(readOnly = true)
public class CollectionQueryService implements CollectionQueryUseCase {

    /** 구매 기록(collection_purchases)이 아직 없어 아무도 구매하지 않은 것으로 봅니다. 구매 작업에서 실제 조회로 바꿉니다. */
    private static final boolean PURCHASE_TABLE_NOT_READY = false;

    private final UserQueryUseCase userQueryUseCase;
    // 보는 사람과 주인의 관계 (팔로워 · 차단, collection → social, blueprint 6.2)
    private final RelationQueryUseCase relationQueryUseCase;
    private final CollectionQueryPort collectionQueryPort;

    public CollectionQueryService(UserQueryUseCase userQueryUseCase, RelationQueryUseCase relationQueryUseCase,
            CollectionQueryPort collectionQueryPort) {
        this.userQueryUseCase = userQueryUseCase;
        this.relationQueryUseCase = relationQueryUseCase;
        this.collectionQueryPort = collectionQueryPort;
    }

    @Override
    public CollectionDetailResult getDetail(Long viewerId, String collectionId) {
        // 1. 삭제되지 않았고 소유자가 정상 회원인 컬렉션 (형식이 틀린 id · 없음 → 404)
        CollectionDetailSource source = collectionQueryPort.findDetail(CollectionInputs.publicId(collectionId), viewerId)
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
        UserSummary owner = source.owner();
        // 2. 관계 → 어디까지 보여 줄지. 볼 수 없으면 있다는 사실도 숨김(404)
        ViewerRelation relation = relationQueryUseCase.relationOf(viewerId, owner.id());
        AccessLevel access = CollectionAccessPolicy.decide(source.visibility(), relation, source.hidden(),
                source.price(), PURCHASE_TABLE_NOT_READY);
        if (access == AccessLevel.NONE) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND);
        }
        // 3. 장소: 잠긴 유료 컬렉션은 앞 몇 곳만 보여 주고 나머지는 개수만
        List<CollectionPlaceItem> places = collectionQueryPort.findPlaces(source.id(), viewerId);
        List<CollectionPlaceItem> shown = access == AccessLevel.PREVIEW
                ? places.subList(0, Math.min(places.size(), CollectionAccessPolicy.PREVIEW_PLACE_COUNT))
                : places;
        return new CollectionDetailResult(owner, relation == ViewerRelation.OWNER, source.summary(),
                List.copyOf(shown), places.size() - shown.size());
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
