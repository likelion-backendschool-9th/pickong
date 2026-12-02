package com.pickong.collection.application.port.out;

import com.pickong.collection.domain.model.Collection;

/** 컬렉션(collections) 쓰기. 구성 장소(collection_places)는 CollectionPlaceCommandPort가 다룹니다. */
public interface CollectionPersistencePort {

    /** 새 컬렉션을 저장하고, id가 채워진 컬렉션을 돌려줍니다. */
    Collection save(Collection collection);
}
