package com.pickong.collection.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.collection.application.dto.AddCollectionPlacesCommand;
import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPlaceSource;
import com.pickong.collection.application.dto.CollectionResult;
import com.pickong.collection.application.dto.CollectionPriceUpdate;
import com.pickong.collection.domain.vo.CollectionSaleStatus;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import com.pickong.collection.application.dto.CollectionStats;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.application.dto.CreateCollectionCommand;
import com.pickong.collection.application.dto.ReorderCollectionPlacesCommand;
import com.pickong.collection.application.dto.UpdateCollectionCommand;
import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionPlaceCommandPort;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.policy.CollectionPlaceOrder.Entry;
import com.pickong.collection.domain.vo.PinColor;
import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.savedplace.application.port.in.SavedPlaceCommandUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.user.application.dto.MyProfile;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** 컬렉션 만들기 · 수정 · 삭제 · 장소 담기 · 순서 바꾸기 서비스: 거절 순서, 403 · 404 구분, 저장 호출, 수정하면서 장소 빼기 */
@ExtendWith(MockitoExtension.class)
class CollectionCommandServiceTest {

    private static final long OWNER_ID = 7L;
    private static final long OTHER_ID = 8L;
    private static final UUID PUBLIC_ID = UUID.randomUUID();
    private static final OffsetDateTime CREATED = OffsetDateTime.parse("2026-11-01T10:00:00+09:00");

    @Mock
    UserQueryUseCase userQueryUseCase;

    @Mock
    RelationQueryUseCase relationQueryUseCase;

    @Mock
    CollectionPersistencePort collectionPersistencePort;

    @Mock
    CollectionQueryPort collectionQueryPort;

    @Mock
    CollectionPlaceCommandPort collectionPlaceCommandPort;

    @Mock
    SavedPlaceCommandUseCase savedPlaceCommandUseCase;

    @Mock
    SellerQueryUseCase sellerQueryUseCase;

    @InjectMocks
    CollectionCommandService service;

    private static Collection stored(Visibility visibility, OffsetDateTime hiddenAt) {
        return Collection.builder()
                .id(1L)
                .publicId(PUBLIC_ID)
                .ownerId(OWNER_ID)
                .title("성수 카페")
                .visibility(visibility)
                .listed(true)
                .pinColor(PinColor.GREEN)
                .hiddenAt(hiddenAt)
                .createdAt(CREATED)
                .updatedAt(CREATED)
                .build();
    }

    /** 상세 쿼리로 보이는 컬렉션 (소유자가 정상 회원). 비어 있으면 소유자가 정상 회원이 아닌 것 */
    private void detailFound(long viewerId) {
        UserSummary owner = new UserSummary(OWNER_ID, UUID.randomUUID(), "seoyeon", "서연", null);
        CollectionSummary card = new CollectionSummary(PUBLIC_ID, "성수 카페", null, null,
                Visibility.PUBLIC, "GREEN", 0, null, true, null, CollectionSaleStatus.FREE, CollectionStats.none());
        given(collectionQueryPort.findDetail(PUBLIC_ID, viewerId))
                .willReturn(Optional.of(new CollectionDetailSource(1L, false, owner, card)));
    }

    private static UpdateCollectionCommand update(long userId, String title, Integer price, List<String> removePlaceIds) {
        return new UpdateCollectionCommand(userId, PUBLIC_ID.toString(), null, title, null, null, null, null, price == null ? CollectionPriceUpdate.keep() : CollectionPriceUpdate.fromProvided(price),
                null, removePlaceIds);
    }

    @Nested
    @DisplayName("만들기")
    class Create {

        @Test
        @DisplayName("공개 범위 · 핀 색을 안 보내면 비공개 · GREEN으로 저장하고 소유자(나)와 함께 돌려준다")
        void defaults() {
            given(collectionPersistencePort.save(any())).willAnswer(invocation -> invocation.getArgument(0));
            given(userQueryUseCase.getMe(OWNER_ID)).willReturn(new MyProfile(UUID.randomUUID(), "seoyeon", "서연",
                    null, null, null, 0, 0, 0, null));

            CollectionResult result = service.create(new CreateCollectionCommand(OWNER_ID, "제주", null, null, null, null));

            ArgumentCaptor<Collection> saved = ArgumentCaptor.forClass(Collection.class);
            verify(collectionPersistencePort).save(saved.capture());
            assertThat(saved.getValue().getVisibility()).isEqualTo(Visibility.PRIVATE);
            assertThat(saved.getValue().getPinColor()).isEqualTo(PinColor.GREEN);
            assertThat(result.mine()).isTrue();
            assertThat(result.owner().username()).isEqualTo("seoyeon");
            assertThat(result.collection().listed()).isTrue();
            assertThat(result.collection().coverImageUrl()).isNull();
        }

        @Test
        @DisplayName("가격 · 모르는 공개 범위는 저장 전에 400")
        void rejectsBeforeSaving() {
            assertThatThrownBy(() -> service.create(new CreateCollectionCommand(OWNER_ID, "제주", null, null, null, 3000)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.PAID_COLLECTION_REQUIRES_PUBLIC);
            assertThatThrownBy(() -> service.create(new CreateCollectionCommand(OWNER_ID, "제주", null, "FRIENDS", null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.INVALID_VISIBILITY);
            verifyNoInteractions(collectionPersistencePort);
        }
    }

    @Nested
    @DisplayName("수정")
    class Update {

        @Test
        @DisplayName("모르는 값은 컬렉션을 읽기 전에 400 (장소도 빼지 않음)")
        void rejectsUnsupportedInputBeforeLoading() {
            assertThatThrownBy(() -> service.update(new UpdateCollectionCommand(OWNER_ID, PUBLIC_ID.toString(), null,
                    null, null, "FRIENDS", null, null, CollectionPriceUpdate.keep(), null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.INVALID_VISIBILITY);
            assertThatThrownBy(() -> service.update(new UpdateCollectionCommand(OWNER_ID, PUBLIC_ID.toString(), null,
                    null, null, null, "RED", null, CollectionPriceUpdate.keep(), null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.INVALID_PIN_COLOR);
            verifyNoInteractions(collectionPersistencePort, collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("형식이 틀린 id · 없거나 삭제된 컬렉션은 404")
        void notFound() {
            assertThatThrownBy(() -> service.update(new UpdateCollectionCommand(OWNER_ID, "bad", null, "a", null,
                    null, null, null, CollectionPriceUpdate.keep(), null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);

            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.empty());
            assertThatThrownBy(() -> service.update(update(OWNER_ID, "a", null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
        }

        @Test
        @DisplayName("남의 컬렉션: 볼 수 있으면 403 COLLECTION_NOT_OWNER, 저장하지 않음")
        void othersVisibleIsForbidden() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, null)));
            detailFound(OTHER_ID);
            given(relationQueryUseCase.relationOf(OTHER_ID, OWNER_ID)).willReturn(ViewerRelation.OTHER);

            assertThatThrownBy(() -> service.update(update(OTHER_ID, "a", null, List.of(UUID.randomUUID().toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_OWNER);
            verify(collectionPersistencePort, never()).update(any());
            verifyNoInteractions(collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("남의 컬렉션: 볼 수 없으면(비공개 · 차단) 있다는 사실도 숨겨 404")
        void othersInvisibleIsNotFound() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            detailFound(OTHER_ID);
            given(relationQueryUseCase.relationOf(OTHER_ID, OWNER_ID)).willReturn(ViewerRelation.FOLLOWER);

            assertThatThrownBy(() -> service.update(update(OTHER_ID, "a", null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
            verify(collectionPersistencePort, never()).update(any());
        }

        @Test
        @DisplayName("남의 컬렉션: 소유자가 정상 회원이 아니면 공개여도 상세처럼 404, 저장하지 않음")
        void othersWithInactiveOwnerIsNotFound() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, null)));
            given(collectionQueryPort.findDetail(PUBLIC_ID, OTHER_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(update(OTHER_ID, "a", null, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
            assertThatThrownBy(() -> service.delete(OTHER_ID, PUBLIC_ID.toString()))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
            verify(collectionPersistencePort, never()).update(any());
            verifyNoInteractions(relationQueryUseCase);
        }

        @Test
        @DisplayName("소유자: 바꾼 컬렉션을 저장하고, 응답은 저장 뒤 다시 읽은 카드 (빈 장소 빼기 목록은 받음)")
        void ownerUpdates() {
            Collection collection = stored(Visibility.PRIVATE, null);
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));
            UserSummary owner = new UserSummary(OWNER_ID, UUID.randomUUID(), "seoyeon", "서연", null);
            CollectionSummary card = new CollectionSummary(PUBLIC_ID, "제주 노을", null, "https://img/1.jpg",
                    Visibility.PUBLIC, "BROWN", 2, null, false, null, CollectionSaleStatus.FREE, CollectionStats.none());
            given(collectionQueryPort.findDetail(PUBLIC_ID, OWNER_ID))
                    .willReturn(Optional.of(new CollectionDetailSource(1L, false, owner, card)));

            CollectionResult result = service.update(new UpdateCollectionCommand(OWNER_ID, PUBLIC_ID.toString(), false,
                    "제주 노을", null, "PUBLIC", "BROWN", null, CollectionPriceUpdate.keep(), null, List.of()));

            verify(collectionPersistencePort).update(collection);
            verifyNoInteractions(collectionPlaceCommandPort);
            assertThat(collection.getTitle()).isEqualTo("제주 노을");
            assertThat(collection.getVisibility()).isEqualTo(Visibility.PUBLIC);
            assertThat(collection.getPinColor()).isEqualTo(PinColor.BROWN);
            assertThat(collection.isListed()).isFalse();
            assertThat(result.mine()).isTrue();
            assertThat(result.owner()).isEqualTo(owner);
            assertThat(result.collection()).isEqualTo(card);
            verifyNoInteractions(relationQueryUseCase);
        }

        @Test
        @DisplayName("소유자라도 관리자 숨김이면 400 COLLECTION_HIDDEN, 저장하지 않고 장소도 빼지 않음")
        void hiddenCannotBeUpdated() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, CREATED)));

            assertThatThrownBy(() -> service.update(update(OWNER_ID, "a", null, List.of(UUID.randomUUID().toString()))))
                    .isInstanceOf(BusinessException.class)
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_HIDDEN);
            verify(collectionPersistencePort, never()).update(any());
            verifyNoInteractions(collectionPlaceCommandPort);
            verify(collectionQueryPort, never()).findItemIds(anyLong(), any());
        }

        @Test
        @DisplayName("장소 빼기: 컬렉션을 저장한 뒤 담긴 구성 행만 지우고, 응답은 그 뒤에 읽음 (중복 · 형식이 틀린 id는 건너뜀)")
        void removesPlacesAfterSaving() {
            Collection collection = stored(Visibility.PRIVATE, null);
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));
            UUID place = UUID.randomUUID();
            given(collectionQueryPort.findItemIds(1L, Set.of(place))).willReturn(List.of(10L));
            detailFound(OWNER_ID);

            service.update(update(OWNER_ID, null, null, List.of(place.toString(), "bad", place.toString())));

            InOrder order = inOrder(collectionPersistencePort, collectionQueryPort, collectionPlaceCommandPort);
            order.verify(collectionQueryPort).findItemIds(1L, Set.of(place));
            order.verify(collectionPlaceCommandPort).deleteItems(1L, List.of(10L));
            order.verify(collectionPersistencePort).update(collection);
            order.verify(collectionQueryPort).findDetail(PUBLIC_ID, OWNER_ID);
        }

        @Test
        @DisplayName("장소 빼기: 컬렉션에 담기지 않은 장소뿐이거나 형식이 틀린 id뿐이면 지우지 않고 200")
        void skipsPlacesNotInCollection() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            UUID notInCollection = UUID.randomUUID();
            given(collectionQueryPort.findItemIds(1L, Set.of(notInCollection))).willReturn(List.of());
            detailFound(OWNER_ID);

            service.update(update(OWNER_ID, null, null, List.of(notInCollection.toString())));
            service.update(update(OWNER_ID, null, null, List.of("bad")));

            verify(collectionQueryPort).findItemIds(anyLong(), any());
            verifyNoInteractions(collectionPlaceCommandPort);
        }
    }

    @Nested
    @DisplayName("장소 담기")
    class AddPlaces {

        private final UUID first = UUID.randomUUID();
        private final UUID second = UUID.randomUUID();

        private AddCollectionPlacesCommand add(long userId, List<String> placeIds) {
            return new AddCollectionPlacesCommand(userId, PUBLIC_ID.toString(), placeIds);
        }

        @Test
        @DisplayName("빈 목록 · 100곳 초과 · 형식이 틀린 id는 컬렉션을 읽기 전에 400")
        void rejectsBeforeLoading() {
            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.NO_PLACE_SELECTED);
            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, List.of())))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.NO_PLACE_SELECTED);
            List<String> tooMany = IntStream.rangeClosed(0, CollectionCommandService.MAX_PLACES_PER_ADD)
                    .mapToObj(i -> UUID.randomUUID().toString()).toList();
            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, tooMany)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.TOO_MANY_PLACES);
            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, List.of(first.toString(), "bad"))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.PLACE_NOT_SAVED);
            verifyNoInteractions(collectionPersistencePort, collectionPlaceCommandPort, savedPlaceCommandUseCase);
        }

        @Test
        @DisplayName("중복을 뺀 100곳까지는 받는다")
        void acceptsDuplicatesUpToLimit() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            given(collectionQueryPort.findSavedPlaces(OWNER_ID, Set.of(first)))
                    .willReturn(List.of(new CollectionPlaceSource(first, 30L, 300L)));
            given(savedPlaceCommandUseCase.lockMineForShare(OWNER_ID, List.of(30L))).willReturn(List.of(30L));
            detailFound(OWNER_ID);
            List<String> repeated = IntStream.rangeClosed(0, CollectionCommandService.MAX_PLACES_PER_ADD)
                    .mapToObj(i -> first.toString()).toList();

            service.addPlaces(add(OWNER_ID, repeated));

            verify(collectionPlaceCommandPort).addItems(1L, List.of(new CollectionPlaceSource(first, 30L, 300L)));
        }

        @Test
        @DisplayName("소유자: 보낸 순서대로 담고, 응답은 담은 뒤 다시 읽은 카드")
        void ownerAddsInRequestOrder() {
            Collection collection = stored(Visibility.PRIVATE, null);
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));
            CollectionPlaceSource firstSaved = new CollectionPlaceSource(first, 10L, 100L);
            CollectionPlaceSource secondSaved = new CollectionPlaceSource(second, 20L, 200L);
            // 조회 결과의 순서와 관계없이 요청 순서를 지킴
            given(collectionQueryPort.findSavedPlaces(OWNER_ID, Set.of(first, second)))
                    .willReturn(List.of(firstSaved, secondSaved));
            given(savedPlaceCommandUseCase.lockMineForShare(OWNER_ID, List.of(10L, 20L))).willReturn(List.of(10L, 20L));
            detailFound(OWNER_ID);

            CollectionResult result = service.addPlaces(add(OWNER_ID, List.of(second.toString(), first.toString())));

            // 저장 장소(savedplace in-port로 공유 잠금) → 컬렉션(배타 잠금) 순서. 저장 장소 삭제와 같은 순서라 교착이 없음 (#348)
            InOrder order = inOrder(collectionQueryPort, savedPlaceCommandUseCase, collectionPersistencePort,
                    collectionPlaceCommandPort);
            order.verify(collectionQueryPort).findSavedPlaces(OWNER_ID, Set.of(first, second));
            order.verify(savedPlaceCommandUseCase).lockMineForShare(OWNER_ID, List.of(10L, 20L));
            order.verify(collectionPersistencePort).findActiveForUpdate(PUBLIC_ID);
            order.verify(collectionPlaceCommandPort).addItems(1L, List.of(secondSaved, firstSaved));
            order.verify(collectionQueryPort).findDetail(PUBLIC_ID, OWNER_ID);
            assertThat(result.mine()).isTrue();
            verify(collectionPersistencePort, never()).update(any());
            verifyNoInteractions(relationQueryUseCase);
        }

        @Test
        @DisplayName("저장하지 않은 장소가 하나라도 섞이면 400 PLACE_NOT_SAVED, 아무것도 담지 않음")
        void rejectsUnsavedPlace() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            given(collectionQueryPort.findSavedPlaces(OWNER_ID, Set.of(first, second)))
                    .willReturn(List.of(new CollectionPlaceSource(first, 10L, 100L)));
            given(savedPlaceCommandUseCase.lockMineForShare(OWNER_ID, List.of(10L))).willReturn(List.of(10L));

            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, List.of(first.toString(), second.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.PLACE_NOT_SAVED);
            verifyNoInteractions(collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("읽은 뒤 잠그기 전에 저장 장소가 지워지면(잠금이 돌려주지 않음) 400 PLACE_NOT_SAVED, 아무것도 담지 않음")
        void rejectsPlaceDeletedBeforeLock() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            given(collectionQueryPort.findSavedPlaces(OWNER_ID, Set.of(first, second))).willReturn(List.of(
                    new CollectionPlaceSource(first, 10L, 100L), new CollectionPlaceSource(second, 20L, 200L)));
            given(savedPlaceCommandUseCase.lockMineForShare(OWNER_ID, List.of(10L, 20L))).willReturn(List.of(10L));

            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, List.of(first.toString(), second.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.PLACE_NOT_SAVED);
            verifyNoInteractions(collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("소유자라도 관리자 숨김이면 400 COLLECTION_HIDDEN, 저장하지 않은 장소가 섞여도 숨김 오류가 먼저")
        void hiddenCannotAdd() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, CREATED)));
            // findSavedPlaces는 빈 목록(저장하지 않음)을 돌려주지만 컬렉션 오류가 우선

            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_HIDDEN);
            verifyNoInteractions(collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("남의 컬렉션: 볼 수 있으면 403, 볼 수 없으면 404, 없으면 404 — 저장 장소 확인보다 먼저, 모두 담지 않음")
        void othersAndMissing() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, null)));
            detailFound(OTHER_ID);
            given(relationQueryUseCase.relationOf(OTHER_ID, OWNER_ID)).willReturn(ViewerRelation.OTHER);
            assertThatThrownBy(() -> service.addPlaces(add(OTHER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_OWNER);

            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            assertThatThrownBy(() -> service.addPlaces(add(OTHER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);

            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.empty());
            assertThatThrownBy(() -> service.addPlaces(add(OWNER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);

            verifyNoInteractions(collectionPlaceCommandPort);
        }
    }

    @Nested
    @DisplayName("장소 순서 바꾸기")
    class ReorderPlaces {

        private final UUID first = UUID.randomUUID();
        private final UUID second = UUID.randomUUID();
        private final UUID hiddenPlace = UUID.randomUUID();

        private ReorderCollectionPlacesCommand reorder(long userId, List<String> placeIds) {
            return new ReorderCollectionPlacesCommand(userId, PUBLIC_ID.toString(), placeIds);
        }

        private void ownedWithItems() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            given(collectionQueryPort.findItemOrder(1L)).willReturn(List.of(
                    new Entry(10L, first), new Entry(20L, hiddenPlace), new Entry(30L, second)));
        }

        @Test
        @DisplayName("빈 목록은 컬렉션을 읽기 전에 400 NO_PLACE_SELECTED")
        void rejectsEmpty() {
            assertThatThrownBy(() -> service.reorderPlaces(reorder(OWNER_ID, null)))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.NO_PLACE_SELECTED);
            assertThatThrownBy(() -> service.reorderPlaces(reorder(OWNER_ID, List.of())))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.NO_PLACE_SELECTED);
            verifyNoInteractions(collectionPersistencePort, collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("소유자: 보낸 장소는 앞에, 안 보낸 장소는 기존 순서로 뒤에 저장하고 응답은 다시 읽은 카드")
        void ownerReorders() {
            ownedWithItems();
            detailFound(OWNER_ID);

            CollectionResult result = service.reorderPlaces(reorder(OWNER_ID, List.of(second.toString(), "bad", first.toString())));

            InOrder order = inOrder(collectionPlaceCommandPort, collectionQueryPort);
            order.verify(collectionPlaceCommandPort).reorderItems(1L, List.of(30L, 10L, 20L));
            order.verify(collectionQueryPort).findDetail(PUBLIC_ID, OWNER_ID);
            assertThat(result.mine()).isTrue();
            verify(collectionPersistencePort, never()).update(any());
        }

        @Test
        @DisplayName("순서가 그대로면 저장하지 않고 카드만 돌려줌")
        void unchangedIsNotSaved() {
            ownedWithItems();
            detailFound(OWNER_ID);

            service.reorderPlaces(reorder(OWNER_ID, List.of(first.toString(), hiddenPlace.toString())));

            verifyNoInteractions(collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("관리자 숨김은 400 COLLECTION_HIDDEN, 순서를 읽거나 저장하지 않음")
        void hiddenCannotReorder() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, CREATED)));

            assertThatThrownBy(() -> service.reorderPlaces(reorder(OWNER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_HIDDEN);
            verify(collectionQueryPort, never()).findItemOrder(anyLong());
            verifyNoInteractions(collectionPlaceCommandPort);
        }

        @Test
        @DisplayName("남의 컬렉션: 볼 수 있으면 403, 볼 수 없으면 404 — 순서를 바꾸지 않음")
        void others() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, null)));
            detailFound(OTHER_ID);
            given(relationQueryUseCase.relationOf(OTHER_ID, OWNER_ID)).willReturn(ViewerRelation.OTHER);
            assertThatThrownBy(() -> service.reorderPlaces(reorder(OTHER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_OWNER);

            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PRIVATE, null)));
            assertThatThrownBy(() -> service.reorderPlaces(reorder(OTHER_ID, List.of(first.toString()))))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);

            verify(collectionQueryPort, never()).findItemOrder(anyLong());
            verifyNoInteractions(collectionPlaceCommandPort);
        }
    }

    @Nested
    @DisplayName("삭제")
    class Delete {

        @Test
        @DisplayName("소유자: 삭제 시각을 남겨 저장한다 (숨긴 컬렉션도)")
        void ownerDeletes() {
            Collection collection = stored(Visibility.PUBLIC, CREATED);
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.of(collection));

            service.delete(OWNER_ID, PUBLIC_ID.toString());

            verify(collectionPersistencePort).update(collection);
            assertThat(collection.getDeletedAt()).isNotNull();
        }

        @Test
        @DisplayName("이미 삭제됐거나 없으면 404")
        void alreadyDeleted() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID)).willReturn(Optional.empty());

            assertThatThrownBy(() -> service.delete(OWNER_ID, PUBLIC_ID.toString()))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);
        }

        @Test
        @DisplayName("남의 컬렉션: 볼 수 있으면 403, 볼 수 없으면 404, 둘 다 저장하지 않음")
        void othersCannotDelete() {
            given(collectionPersistencePort.findActiveForUpdate(PUBLIC_ID))
                    .willReturn(Optional.of(stored(Visibility.PUBLIC, null)));
            detailFound(OTHER_ID);
            given(relationQueryUseCase.relationOf(OTHER_ID, OWNER_ID)).willReturn(ViewerRelation.FOLLOWER);
            assertThatThrownBy(() -> service.delete(OTHER_ID, PUBLIC_ID.toString()))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_OWNER);

            given(relationQueryUseCase.relationOf(OTHER_ID, OWNER_ID)).willReturn(ViewerRelation.BLOCKED);
            assertThatThrownBy(() -> service.delete(OTHER_ID, PUBLIC_ID.toString()))
                    .extracting("errorCode").isEqualTo(CollectionErrorCode.COLLECTION_NOT_FOUND);

            verify(collectionPersistencePort, never()).update(any());
        }
    }
}
