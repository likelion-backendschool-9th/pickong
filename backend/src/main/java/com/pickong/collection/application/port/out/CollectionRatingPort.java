package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.CollectionStats;
import java.time.OffsetDateTime;
import java.util.Optional;

/** 컬렉션 별점. 구매 행 잠금은 {@link PurchasePersistencePort}가 담당합니다. */
public interface CollectionRatingPort {

    Optional<Integer> findScore(long collectionId, long userId);

    void save(long collectionId, long userId, int score, OffsetDateTime at);

    void delete(long collectionId, long userId);

    CollectionStats stats(long collectionId);
}
