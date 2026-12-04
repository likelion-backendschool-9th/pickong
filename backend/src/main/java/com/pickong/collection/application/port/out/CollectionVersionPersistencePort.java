package com.pickong.collection.application.port.out;

import com.pickong.collection.domain.model.CollectionVersion;
import java.util.Optional;

public interface CollectionVersionPersistencePort {
    Optional<CollectionVersion> findLatest(long collectionId);

    Optional<CollectionVersion> findById(long versionId);
    long insert(CollectionVersion version);
}
