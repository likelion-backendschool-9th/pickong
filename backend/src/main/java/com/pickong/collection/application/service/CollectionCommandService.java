package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.dto.CreateCollectionCommand;
import com.pickong.collection.application.dto.UpdateCollectionCommand;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionPlaceCommandPort;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.policy.CollectionAccessPolicy;
import com.pickong.collection.domain.policy.CollectionAccessPolicy.AccessLevel;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 컬렉션 만들기 · 수정 · 삭제. 유료 가격은 판매 자격 확인(SellerQueryUseCase)이 생긴 뒤 받습니다. */
@Service
@Transactional
public class CollectionCommandService implements CollectionCommandUseCase {

    /** 공개 범위를 정하지 않았을 때 (ERD · DB 기본값, mock · 화면 기본값과 같음) */
    static final Visibility DEFAULT_VISIBILITY = Visibility.PRIVATE;

    private final UserQueryUseCase userQueryUseCase;
    // 남의 컬렉션을 수정 · 삭제하려 할 때 403(볼 수 있음)과 404(볼 수 없음)를 가르는 관계 판정 (collection → social, blueprint 6.2)
    private final RelationQueryUseCase relationQueryUseCase;
    private final CollectionPersistencePort collectionPersistencePort;
    private final CollectionQueryPort collectionQueryPort;
    private final CollectionPlaceCommandPort collectionPlaceCommandPort;

    public CollectionCommandService(UserQueryUseCase userQueryUseCase, RelationQueryUseCase relationQueryUseCase,
            CollectionPersistencePort collectionPersistencePort, CollectionQueryPort collectionQueryPort,
            CollectionPlaceCommandPort collectionPlaceCommandPort) {
        this.userQueryUseCase = userQueryUseCase;
        this.relationQueryUseCase = relationQueryUseCase;
        this.collectionPersistencePort = collectionPersistencePort;
        this.collectionQueryPort = collectionQueryPort;
        this.collectionPlaceCommandPort = collectionPlaceCommandPort;
    }

    @Override
    public CollectionResult create(CreateCollectionCommand command) {
        rejectPrice(command.price());
        Visibility visibility = CollectionInputs.visibilityOrNull(command.visibility());
        Collection collection = collectionPersistencePort.save(Collection.create(
                command.userId(), command.title(), command.description(),
                visibility == null ? DEFAULT_VISIBILITY : visibility,
                PinColor.fromNullable(command.pinColor()), OffsetDateTime.now()));
        return new CollectionResult(CollectionOwners.me(userQueryUseCase, command.userId()), true, created(collection));
    }

    @Override
    public CollectionResult update(UpdateCollectionCommand command) {
        // 1. 요청 자체가 지원하지 않는 내용이면 컬렉션을 읽기 전에 거절
        rejectPrice(command.price());
        Visibility visibility = CollectionInputs.visibilityOrNull(command.visibility());
        PinColor pinColor = command.pinColor() == null ? null : PinColor.fromNullable(command.pinColor());
        Set<UUID> removePlaceIds = CollectionInputs.placePublicIds(command.removePlaceIds());

        // 2. 잠그고 읽기 → 내 것인지 → 값 바꾸기(숨김 · 입력 확인은 도메인)
        Collection collection = loadOwnedForUpdate(command.userId(), command.collectionId());
        collection.update(command.listed(), command.title(), command.description(), visibility, pinColor,
                command.pinIcon(), OffsetDateTime.now());
        collectionPersistencePort.update(collection);

        // 3. 장소 빼기 (값 확인 · 저장이 끝난 뒤라 실패한 수정에서는 장소도 빠지지 않음)
        removePlaces(collection.getId(), removePlaceIds);

        // 4. 응답은 목록과 같은 카드 (표지 · 장소 수는 장소를 뺀 뒤 기준)
        CollectionDetailSource saved = collectionQueryPort.findDetail(collection.getPublicId(), command.userId())
                .orElseThrow(() -> new IllegalStateException("방금 수정한 컬렉션을 읽지 못했습니다: " + collection.getPublicId()));
        return new CollectionResult(saved.owner(), true, saved.summary());
    }

    @Override
    public void delete(long userId, String collectionId) {
        Collection collection = loadOwnedForUpdate(userId, collectionId);
        collection.delete(OffsetDateTime.now());
        collectionPersistencePort.update(collection);
    }

    /**
     * 삭제되지 않은 컬렉션을 잠그고 읽은 뒤 소유자인지 확인합니다.
     * 남의 것이면 상세 조회와 같은 기준으로 볼 수 있을 때만 403, 볼 수 없으면 있다는 사실을 숨기려 404입니다.
     * 소유자가 정상(ACTIVE) 회원이 아니면 상세 조회처럼 404입니다 (상세 쿼리로 판단).
     */
    private Collection loadOwnedForUpdate(long userId, String collectionId) {
        Collection collection = collectionPersistencePort.findActiveForUpdate(CollectionInputs.publicId(collectionId))
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
        if (collection.isOwnedBy(userId)) {
            return collection;
        }
        if (collectionQueryPort.findDetail(collection.getPublicId(), userId).isEmpty()) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND);
        }
        ViewerRelation relation = relationQueryUseCase.relationOf(userId, collection.getOwnerId());
        AccessLevel access = CollectionAccessPolicy.decide(collection.getVisibility(), relation, collection.isHidden(),
                collection.getPrice(), false);
        throw new BusinessException(access == AccessLevel.NONE
                ? CollectionErrorCode.COLLECTION_NOT_FOUND
                : CollectionErrorCode.COLLECTION_NOT_OWNER);
    }

    /** 컬렉션에서 장소를 뺍니다. 저장 장소(saved_places)는 남고, 담기지 않은 장소는 건너뜁니다. */
    private void removePlaces(long collectionId, Set<UUID> placePublicIds) {
        if (placePublicIds.isEmpty()) {
            return;
        }
        List<Long> itemIds = collectionQueryPort.findItemIds(collectionId, placePublicIds);
        if (!itemIds.isEmpty()) {
            collectionPlaceCommandPort.deleteItems(collectionId, itemIds);
        }
    }

    private static void rejectPrice(Integer price) {
        if (price != null) {
            throw new BusinessException(CollectionErrorCode.PAID_COLLECTION_NOT_SUPPORTED);
        }
    }

    /** 방금 만든 컬렉션은 장소가 없어 표지도 없습니다. */
    private static CollectionSummary created(Collection c) {
        return new CollectionSummary(c.getPublicId(), c.getTitle(), c.getDescription(), null,
                c.getVisibility(), c.getPinColor().name(), c.getPlaceCount(), c.getPrice(), c.isListed(), c.getPinIcon());
    }
}
