package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionVersionSummary;
import com.pickong.collection.domain.model.CollectionVersion;
import java.util.List;
import java.util.Optional;

public interface CollectionVersionPersistencePort {
    Optional<CollectionVersion> findLatest(long collectionId);

    Optional<CollectionVersion> findById(long versionId);

    /** 컬렉션의 판매 버전을 최신(번호 큰 것)부터. 장소는 읽지 않습니다. */
    List<CollectionVersionSummary> findSummaries(long collectionId);

    /** 컬렉션의 그 번호 버전과 장소(순서대로). */
    Optional<CollectionVersion> findByVersionNo(long collectionId, int versionNo);

    long insert(CollectionVersion version);
}
