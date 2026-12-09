package com.pickong.collection.application.port.out;

import com.pickong.collection.domain.model.Collection;
import com.pickong.collection.domain.policy.CollectionOrder;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** 컬렉션(collections) 쓰기. 구성 장소(collection_places)는 CollectionPlaceCommandPort가 다룹니다. */
public interface CollectionPersistencePort {

    /** 새 컬렉션을 저장하고, id가 채워진 컬렉션을 돌려줍니다. */
    Collection save(Collection collection);

    /**
     * 삭제되지 않은 컬렉션을 행 잠금(SELECT … FOR UPDATE)과 함께 읽습니다. 수정 · 삭제 전에 부릅니다.
     * 잠금은 트랜잭션이 끝날 때까지 유지되어, 동시에 온 수정 · 삭제가 서로의 결과를 덮어쓰지 않습니다
     * (예: 삭제된 컬렉션을 수정이 되살리는 일).
     */
    Optional<Collection> findActiveForUpdate(UUID publicId);

    /** 탈퇴 정리용: 회원의 삭제되지 않은 컬렉션을 모두 id 순서로 행 잠금과 함께 읽습니다. 없으면 빈 목록입니다. */
    List<Collection> findAllActiveByOwnerForUpdate(long ownerId);

    /** 결제 target_id(내부 id)로 삭제되지 않은 컬렉션을 읽습니다. 잠그지 않습니다. */
    Optional<Collection> findActiveById(long id);

    /**
     * 구매 기록에 남길 공개 id입니다. 삭제·비공개 여부와 관계없이 행이 있으면 반환합니다.
     * 구매 목록은 현재 판매 상태가 아니라 이 식별자만 사용합니다.
     */
    Optional<UUID> findPublicIdById(long id);

    /**
     * 관리자가 숨긴 컬렉션인지. 삭제된 컬렉션도 봅니다 (구매자 스냅샷 열람 차단, #352 후속).
     * 행이 없으면 false입니다.
     */
    boolean isHiddenById(long id);

    /** {@link #findActiveById}와 같은 컬렉션을 행 잠금과 함께 읽습니다. */
    Optional<Collection> findActiveByIdForUpdate(long id);

    /**
     * 순서 바꾸기용 (#584): 회원의 삭제되지 않은 컬렉션을 모두 행 잠금과 함께 읽어, 지금 순서(sort_order, id)대로 돌려줍니다.
     * 관리자 숨김 컬렉션도 포함합니다. 잠금은 다른 여러 행 잠금(탈퇴 정리)과 같이 id 순서로 걸어 교착을 피합니다.
     */
    List<CollectionOrder.Entry> findOrderForUpdate(long ownerId);

    /** 컬렉션 id를 이 순서대로 0부터 번호(sort_order)를 매깁니다. {@link #findOrderForUpdate}로 잠근 뒤 부릅니다. */
    void updateOrder(long ownerId, List<Long> collectionIds);

    /** {@link #findActiveForUpdate}로 읽은 컬렉션의 바꿀 수 있는 값(노출 · 제목 · 설명 · 공개 범위 · 핀 · 삭제 시각)을 저장합니다. */
    void update(Collection collection);
}
