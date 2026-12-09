package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.AddCollectionPlacesCommand;
import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPlaceSource;
import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.CollectionStats;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.dto.CreateCollectionCommand;
import com.pickong.collection.application.dto.CollectionPriceUpdate.Action;
import com.pickong.collection.application.dto.ReorderCollectionPlacesCommand;
import com.pickong.collection.application.dto.ReorderCollectionsCommand;
import com.pickong.collection.application.dto.UserCollectionsResult;
import com.pickong.collection.application.dto.UpdateCollectionCommand;
import com.pickong.collection.application.port.in.CollectionCommandUseCase;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionPlaceCommandPort;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.policy.CollectionAccessPolicy;
import com.pickong.collection.domain.policy.CollectionAccessPolicy.AccessLevel;
import com.pickong.collection.domain.policy.CollectionOrder;
import com.pickong.collection.domain.policy.CollectionPlaceOrder;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.OffsetDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class CollectionCommandService implements CollectionCommandUseCase {

    /** 공개 범위를 정하지 않았을 때 (ERD · DB 기본값, mock · 화면 기본값과 같음) */
    static final Visibility DEFAULT_VISIBILITY = Visibility.PRIVATE;

    /** 한 번에 담을 수 있는 장소 수 (저장 장소 API의 MAX_IDS_PER_REQUEST와 같음) */
    static final int MAX_PLACES_PER_ADD = 100;

    private final UserQueryUseCase userQueryUseCase;
    private final SellerQueryUseCase sellerQueryUseCase;
    // 남의 컬렉션을 수정 · 삭제하려 할 때 403(볼 수 있음)과 404(볼 수 없음)를 가르는 관계 판정 (collection → social, blueprint 6.2)
    private final RelationQueryUseCase relationQueryUseCase;
    private final CollectionPersistencePort collectionPersistencePort;
    private final CollectionQueryPort collectionQueryPort;
    private final CollectionPlaceCommandPort collectionPlaceCommandPort;
    // 담는 동안 저장 장소 행을 잠그는 일은 그 테이블의 주인인 savedplace에 맡김 (collection → savedplace, blueprint 6.1 · 6.2, #348)
    private final SavedPlaceCommandUseCase savedPlaceCommandUseCase;

    public CollectionCommandService(UserQueryUseCase userQueryUseCase, RelationQueryUseCase relationQueryUseCase,
            CollectionPersistencePort collectionPersistencePort, CollectionQueryPort collectionQueryPort,
            CollectionPlaceCommandPort collectionPlaceCommandPort, SavedPlaceCommandUseCase savedPlaceCommandUseCase,
            SellerQueryUseCase sellerQueryUseCase) {
        this.userQueryUseCase = userQueryUseCase;
        this.sellerQueryUseCase = sellerQueryUseCase;
        this.relationQueryUseCase = relationQueryUseCase;
        this.collectionPersistencePort = collectionPersistencePort;
        this.collectionQueryPort = collectionQueryPort;
        this.collectionPlaceCommandPort = collectionPlaceCommandPort;
        this.savedPlaceCommandUseCase = savedPlaceCommandUseCase;
    }

    @Override
    public CollectionResult create(CreateCollectionCommand command) {
        Visibility visibility = CollectionInputs.visibilityOrNull(command.visibility());
        Collection collection = Collection.create(
                command.userId(), command.title(), command.description(),
                visibility == null ? DEFAULT_VISIBILITY : visibility,
                PinColor.fromNullable(command.pinColor()), OffsetDateTime.now());
        collection.configureSale(command.price(), false, 0);
        if (command.price() != null) {
            requireSeller(sellerQueryUseCase.lockEligibility(command.userId()).canSell());
        }
        Collection saved = collectionPersistencePort.save(collection);
        return new CollectionResult(CollectionOwners.me(userQueryUseCase, command.userId()), true, created(saved));
    }

    @Override
    public CollectionResult update(UpdateCollectionCommand command) {
        CollectionSaleStatus requestedSale = requestedSale(command.saleStatus());
        boolean starting = requestedSale == CollectionSaleStatus.ON_SALE;
        boolean needsSeller = starting || command.price().action() == Action.SET;
        // Take seller locks before the collection lock, but check authorization and the final input first.
        boolean eligible = !needsSeller || sellerQueryUseCase.lockEligibility(command.userId()).canSell();
        Visibility visibility = CollectionInputs.visibilityOrNull(command.visibility());
        PinColor pinColor = command.pinColor() == null ? null : PinColor.fromNullable(command.pinColor());
        Set<UUID> removePlaceIds = CollectionInputs.placePublicIds(command.removePlaceIds());

        Collection collection = loadOwnedForUpdate(command.userId(), command.collectionId());
        collection.update(command.listed(), command.title(), command.description(), visibility, pinColor,
                command.pinIcon(), OffsetDateTime.now());
        Integer previousPrice = collection.getPrice();
        Integer price = command.price().applyTo(previousPrice);
        if (price == null && requestedSale != null) {
            throw new BusinessException(CollectionErrorCode.INVALID_COLLECTION_SALE_STATUS);
        }
        boolean keepSelling = price != null && requestedSale == null && collection.isSaleEnabled();
        collection.configureSale(price, false, 0);
        requireSeller(eligible || (!starting && Objects.equals(price, previousPrice)));

        removePlaces(collection.getId(), removePlaceIds);
        if (starting || keepSelling) {
            int publicPlaces = collectionPlaceCommandPort.lockPublicPlacesForSale(collection.getId());
            collection.configureSale(price, starting || publicPlaces >= 3, publicPlaces);
        }
        collectionPersistencePort.update(collection);
        return card(collection, command.userId());
    }

    @Override
    public CollectionResult addPlaces(AddCollectionPlacesCommand command) {
        // 1. 요청은 컬렉션을 읽기 전에 확인 (형식이 틀린 id는 저장했을 수 없는 장소)
        Set<UUID> placeIds = CollectionInputs.savedPlacePublicIds(command.placeIds());
        if (placeIds.isEmpty()) {
            throw new BusinessException(CollectionErrorCode.NO_PLACE_SELECTED);
        }
        if (placeIds.size() > MAX_PLACES_PER_ADD) {
            throw new BusinessException(CollectionErrorCode.TOO_MANY_PLACES);
        }

        // 2. 내 저장 장소를 읽고, 컬렉션보다 먼저 공유 잠금 (#348)
        //    저장 장소 삭제와 같은 순서(저장 장소 → 컬렉션)로 잠가야 교착이 없음
        //    읽은 뒤 잠그기 전에 삭제가 끼어들면 잠금이 그 행을 돌려주지 않으므로, 잠근 행만 저장 장소로 침
        //    요청자 본인의 저장 장소만 읽으므로 컬렉션 확인 전에 읽어도 드러나는 정보가 없음
        Map<UUID, CollectionPlaceSource> saved = lockSavedPlaces(command.userId(), placeIds);

        // 3. 컬렉션 잠그고 읽기 → 내 것인지 → 숨김이 아닌지 (오류 우선순위는 저장 장소 확인보다 먼저)
        Collection collection = loadOwnedForUpdate(command.userId(), command.collectionId());
        collection.ensureEditable();

        // 4. 모두 내 저장 장소여야 함. 하나라도 아니면 아무것도 담지 않음
        if (!saved.keySet().containsAll(placeIds)) {
            throw new BusinessException(CollectionErrorCode.PLACE_NOT_SAVED);
        }

        // 5. 보낸 순서대로 맨 뒤에 담기 (이미 담긴 장소는 건너뜀)
        collectionPlaceCommandPort.addItems(collection.getId(), placeIds.stream().map(saved::get).toList());
        // A place disappearing concurrently must either observe this new membership or make this write retry.
        if (collection.isSaleEnabled() && collectionPlaceCommandPort.lockPublicPlacesForSale(collection.getId()) < 3) {
            collection.configureSale(collection.getPrice(), false, 0);
            collectionPersistencePort.update(collection);
        }
        return card(collection, command.userId());
    }

    /** 내 저장 장소 중 placeIds를 읽고 savedplace에 공유 잠금을 맡긴 뒤, 잠근 것만 장소 공개 id별로 돌려줍니다. */
    private Map<UUID, CollectionPlaceSource> lockSavedPlaces(long userId, Set<UUID> placeIds) {
        List<CollectionPlaceSource> found = collectionQueryPort.findSavedPlaces(userId, placeIds);
        if (found.isEmpty()) {
            return Map.of();
        }
        Set<Long> locked = Set.copyOf(savedPlaceCommandUseCase.lockMineForShare(userId,
                found.stream().map(CollectionPlaceSource::savedPlaceId).toList()));
        return found.stream()
                .filter(source -> locked.contains(source.savedPlaceId()))
                .collect(Collectors.toMap(CollectionPlaceSource::placePublicId, Function.identity()));
    }

    @Override
    public void delete(long userId, String collectionId) {
        Collection collection = loadOwnedForUpdate(userId, collectionId);
        collection.delete(OffsetDateTime.now());
        collectionPersistencePort.update(collection);
    }

    @Override
    public void deleteAllOf(long userId) {
        OffsetDateTime now = OffsetDateTime.now();
        for (Collection collection : collectionPersistencePort.findAllActiveByOwnerForUpdate(userId)) {
            collection.delete(now);
            collectionPersistencePort.update(collection);
        }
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
                collection.getPrice());
        throw new BusinessException(access == AccessLevel.NONE
                ? CollectionErrorCode.COLLECTION_NOT_FOUND
                : CollectionErrorCode.COLLECTION_NOT_OWNER);
    }

    @Override
    public CollectionResult reorderPlaces(ReorderCollectionPlacesCommand command) {
        // 1. 빈 요청은 컬렉션을 읽기 전에 거절 (형식이 틀린 id는 컬렉션에 없는 장소처럼 건너뜀)
        if (command.placeIds() == null || command.placeIds().isEmpty()) {
            throw new BusinessException(CollectionErrorCode.NO_PLACE_SELECTED);
        }
        List<UUID> requested = List.copyOf(CollectionInputs.placePublicIds(command.placeIds()));

        // 2. 잠그고 읽기 → 내 것인지 → 숨김이 아닌지
        Collection collection = loadOwnedForUpdate(command.userId(), command.collectionId());
        collection.ensureEditable();

        // 3. 보낸 장소는 앞에, 나머지는 기존 순서로 뒤에. 바뀌었을 때만 저장
        List<CollectionPlaceOrder.Entry> current = collectionQueryPort.findItemOrder(collection.getId());
        List<Long> next = CollectionPlaceOrder.reorder(current, requested);
        if (!next.equals(CollectionPlaceOrder.itemIds(current))) {
            collectionPlaceCommandPort.reorderItems(collection.getId(), next);
        }

        // 4. 응답 카드 (표지는 순서상 첫 사진이라 바뀔 수 있음)
        return card(collection, command.userId());
    }

    @Override
    public UserCollectionsResult reorderCollections(ReorderCollectionsCommand command) {
        // 1. 빈 요청은 거절 (형식이 틀린 id는 내 것이 아닌 컬렉션처럼 건너뜀)
        if (command.collectionIds() == null || command.collectionIds().isEmpty()) {
            throw new BusinessException(CollectionErrorCode.NO_COLLECTION_SELECTED);
        }
        List<UUID> requested = List.copyOf(CollectionInputs.collectionPublicIds(command.collectionIds()));

        // 2. 내 컬렉션을 모두 잠그고 지금 순서대로 읽기 (동시에 온 순서 바꾸기가 서로 덮어쓰지 않게)
        List<CollectionOrder.Entry> current = collectionPersistencePort.findOrderForUpdate(command.userId());

        // 3. 보낸 컬렉션은 앞에, 나머지는 기존 순서로 뒤에. 바뀌었을 때만 0부터 다시 번호를 매김
        List<Long> next = CollectionOrder.reorder(current, requested);
        if (!next.equals(CollectionOrder.ids(current))) {
            collectionPersistencePort.updateOrder(command.userId(), next);
        }

        // 4. 응답은 GET /collections와 같은 내 목록
        Set<Visibility> all = EnumSet.allOf(Visibility.class);
        return new UserCollectionsResult(CollectionOwners.me(userQueryUseCase, command.userId()), true,
                collectionQueryPort.findByOwner(command.userId(), all, command.userId()));
    }

    /** 바꾼 뒤 다시 읽은 카드 (목록과 같은 모양, 표지 · 장소 수는 바뀐 구성 기준) */
    private CollectionResult card(Collection collection, long userId) {
        CollectionDetailSource saved = collectionQueryPort.findDetail(collection.getPublicId(), userId)
                .orElseThrow(() -> new IllegalStateException("방금 바꾼 컬렉션을 읽지 못했습니다: " + collection.getPublicId()));
        return new CollectionResult(saved.owner(), true, saved.summary());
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

    private static void requireSeller(boolean eligible) {
        if (!eligible) {
            throw new BusinessException(CollectionErrorCode.CREATOR_SELLING_NOT_ALLOWED);
        }
    }

    private static CollectionSaleStatus requestedSale(String value) {
        if (value == null) {
            return null;
        }
        return switch (value) {
            case "PAUSED" -> CollectionSaleStatus.PAUSED;
            case "ON_SALE" -> CollectionSaleStatus.ON_SALE;
            default -> throw new BusinessException(CollectionErrorCode.INVALID_COLLECTION_SALE_STATUS);
        };
    }

    /** 방금 만든 컬렉션은 장소가 없어 표지도 없습니다. */
    private static CollectionSummary created(Collection c) {
        return new CollectionSummary(c.getPublicId(), c.getTitle(), c.getDescription(), null,
                c.getVisibility(), c.getPinColor().name(), c.getPlaceCount(), c.getPrice(), c.isListed(), c.getPinIcon(),
                c.getPrice() == null ? CollectionSaleStatus.FREE : CollectionSaleStatus.PAUSED, CollectionStats.none());
    }
}
