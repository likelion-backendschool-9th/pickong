package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionPlaceSource;
import java.util.Collection;
import java.util.List;

/** 컬렉션 구성 장소(collection_places) 쓰기. */
public interface CollectionPlaceCommandPort {
    int lockPublicPlacesForSale(long collectionId);


    /** 저장 장소를 담은 구성 행을 지우고, 지운 만큼 각 컬렉션의 place_count를 줄입니다. */
    void deleteBySavedPlaceIds(Collection<Long> savedPlaceIds);

    /** 한 컬렉션의 구성 행(collection_places.id)을 지우고, 실제로 지운 만큼 그 컬렉션의 place_count를 줄입니다. */
    void deleteItems(long collectionId, Collection<Long> itemIds);

    /**
     * 한 컬렉션의 맨 뒤에 장소를 주어진 순서대로 담고, 새로 담은 만큼 place_count를 늘립니다.
     * 이미 담긴 저장 장소는 건너뜁니다. 컬렉션 행을 잠근 뒤(findActiveForUpdate) 불러야 순서가 겹치지 않습니다.
     */
    void addItems(long collectionId, List<CollectionPlaceSource> items);

    /**
     * 한 컬렉션의 구성 행 순서(sort_order)를 주어진 순서대로 0부터 다시 매깁니다. place_count는 바뀌지 않습니다.
     * 컬렉션 행을 잠근 뒤(findActiveForUpdate) 불러야 그 사이에 담기 · 빼기가 끼어들지 않습니다.
     */
    void reorderItems(long collectionId, List<Long> itemIds);
}
