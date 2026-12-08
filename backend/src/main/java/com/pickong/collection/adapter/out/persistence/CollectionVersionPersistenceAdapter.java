package com.pickong.collection.adapter.out.persistence;

import com.pickong.collection.adapter.out.persistence.entity.CollectionVersionJpaEntity;
import com.pickong.collection.adapter.out.persistence.entity.CollectionVersionPlaceJpaEntity;
import com.pickong.collection.adapter.out.persistence.repository.CollectionVersionJpaRepository;
import com.pickong.collection.adapter.out.persistence.repository.CollectionVersionPlaceJpaRepository;
import com.pickong.collection.application.dto.CollectionVersionSummary;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.domain.model.CollectionVersion;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Component
@RequiredArgsConstructor
public class CollectionVersionPersistenceAdapter implements CollectionVersionPersistencePort {
    private final CollectionVersionJpaRepository versions;
    private final CollectionVersionPlaceJpaRepository places;
    private final JsonMapper json;

    @Override
    public Optional<CollectionVersion> findLatest(long collectionId) {
        return versions.findFirstByCollectionIdOrderByVersionNoDesc(collectionId).map(this::withPlaces);
    }

    @Override
    public Optional<CollectionVersion> findById(long versionId) {
        return versions.findById(versionId).map(this::withPlaces);
    }

    @Override
    public List<CollectionVersionSummary> findSummaries(long collectionId) {
        return versions.findByCollectionIdOrderByVersionNoDesc(collectionId).stream()
                .map(version -> new CollectionVersionSummary(version.getVersionNo(), version.getTitle(),
                        version.getDescription(), version.getPlaceCount(), version.getCreatedAt()))
                .toList();
    }

    @Override
    public Optional<CollectionVersion> findByVersionNo(long collectionId, int versionNo) {
        return versions.findByCollectionIdAndVersionNo(collectionId, versionNo).map(this::withPlaces);
    }

    private CollectionVersion withPlaces(CollectionVersionJpaEntity version) {
        return version.toDomain(places.findByVersionIdOrderByPositionAsc(version.getId()).stream()
                .map(place -> place.toDomain(json)).toList());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public long insert(CollectionVersion version) {
        long versionId = versions.saveAndFlush(CollectionVersionJpaEntity.insertFrom(version)).getId();
        var snapshotPlaces = version.places().stream()
                .map(place -> CollectionVersionPlaceJpaEntity.insertFrom(versionId, place, version.createdAt(), json))
                .toList();
        if (places.saveAllAndFlush(snapshotPlaces).size() != version.placeCount()) {
            throw new IllegalStateException("Incomplete collection version " + versionId);
        }
        return versionId;
    }
}
