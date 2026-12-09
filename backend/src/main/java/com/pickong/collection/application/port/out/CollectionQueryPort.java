package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionDetailSource;
import com.pickong.collection.application.dto.CollectionPlaceItem;
import com.pickong.collection.application.dto.CollectionPlaceSource;
import com.pickong.collection.application.dto.CollectionPreview;
import com.pickong.collection.application.dto.CollectionSummary;
import com.pickong.collection.domain.policy.CollectionPlaceOrder;
import com.pickong.collection.domain.model.CollectionVersionPlace;
import com.pickong.common.domain.Visibility;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** 컬렉션 화면 조회. */
public interface CollectionQueryPort {

    /**
     * 소유자의 컬렉션 중 공개 범위가 visibilities에 들어가는 것. 삭제 · 숨김은 빼고 소유자가 정한 순서(sort_order, id, #584)입니다.
     *
     * @param viewerId 표지로 쓸 장소 사진을 고를 때, 이 회원이 볼 수 있는 장소만 씁니다 (직접 추가한 비공개 장소)
     */
    List<CollectionSummary> findByOwner(long ownerId, Set<Visibility> visibilities, long viewerId);

    /**
     * 삭제되지 않았고 소유자가 정상(ACTIVE) 회원인 컬렉션 한 건. 공개 범위 · 숨김은 거르지 않습니다 (서비스가 판단).
     *
     * @param viewerId 표지 계산 기준. 비로그인이면 null (전체 공개 장소만)
     */
    Optional<CollectionDetailSource> findDetail(UUID publicId, Long viewerId);

    /**
     * 컬렉션에 담긴 장소를 순서(sort_order)대로. 삭제된 장소와, viewerId가 아닌 회원이 직접 추가한 비공개 장소는 뺍니다.
     *
     * @param viewerId savedByMe · 비공개 장소 판단 기준. 비로그인이면 null
     */
    List<CollectionPlaceItem> findPlaces(long collectionId, Long viewerId);

    CollectionPreview findPreview(long collectionId, Long viewerId);

    List<CollectionVersionPlace> findSnapshotPlaces(long collectionId);

    /**
     * 컬렉션에 담긴 장소 중 공개 id가 placePublicIds에 들어가는 구성 행(collection_places.id).
     * 소유자가 빼는 것이라 삭제된 장소 · 비공개 장소도 거르지 않습니다. 담기지 않은 장소는 결과에 없습니다.
     */
    List<Long> findItemIds(long collectionId, Set<UUID> placePublicIds);

    /**
     * ownerId가 내 지도에 저장한 장소 중 공개 id가 placePublicIds에 들어가는 것 (삭제된 장소는 뺌).
     * 저장하지 않은 장소는 결과에 없습니다. 순서는 정하지 않습니다.
     * <p>읽기만 하고 잠그지 않습니다(다른 모듈 테이블, blueprint 6.1). 잠금은 savedplace in-port가 겁니다(#348).
     */
    List<CollectionPlaceSource> findSavedPlaces(long ownerId, Set<UUID> placePublicIds);

    /** 컬렉션 구성 행 전부를 지금 순서(sort_order, id)대로. 보이지 않는 장소(삭제 · 남의 비공개)도 포함합니다. */
    List<CollectionPlaceOrder.Entry> findItemOrder(long collectionId);
}
