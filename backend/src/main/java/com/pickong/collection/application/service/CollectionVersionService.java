package com.pickong.collection.application.service;

import com.pickong.collection.application.port.out.CollectionPersistencePort;
import com.pickong.collection.application.port.out.CollectionPlaceCommandPort;
import com.pickong.collection.application.port.out.CollectionQueryPort;
import com.pickong.collection.application.port.out.CollectionVersionPersistencePort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.collection.domain.model.CollectionVersion;
import com.pickong.collection.domain.policy.VersionSnapshotPolicy;
import com.pickong.common.domain.Visibility;
import com.pickong.common.error.BusinessException;
import com.pickong.creator.application.port.in.SellerQueryUseCase;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CollectionVersionService {
    private final SellerQueryUseCase sellers;
    private final CollectionPersistencePort collections;
    private final CollectionPlaceCommandPort places;
    private final CollectionQueryPort query;
    private final CollectionVersionPersistencePort versions;

    /** Intended for the purchase confirmation transaction. No HTTP handler or scheduler invokes this service. */
    @Transactional
    public long createOrReuse(long sellerId, UUID collectionId) {
        if (!sellers.lockEligibility(sellerId).canSell()) {
            throw new BusinessException(CollectionErrorCode.CREATOR_SELLING_NOT_ALLOWED);
        }
        var collection = collections.findActiveForUpdate(collectionId)
                .filter(value -> value.isOwnedBy(sellerId))
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
        if (collection.isHidden() || !collection.isSaleEnabled() || collection.getPrice() == null
                || collection.getVisibility() != Visibility.PUBLIC) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_ON_SALE);
        }
        // Same lock and NOWAIT conflict translation as a sale transition.
        if (places.lockPublicPlacesForSale(collection.getId()) < 3) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_READY_FOR_SALE);
        }
        var snapshotPlaces = query.findSnapshotPlaces(collection.getId());
        if (snapshotPlaces.size() < 3) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_NOT_READY_FOR_SALE);
        }
        byte[] fingerprint = VersionSnapshotPolicy.fingerprint(collection.getTitle(), collection.getDescription(),
                collection.getPinColor(), collection.getPinIcon(), snapshotPlaces);
        var latest = versions.findLatest(collection.getId());
        if (latest.isPresent() && VersionSnapshotPolicy.matches(latest.get(), fingerprint)) {
            return latest.get().id();
        }
        int next = latest.map(version -> Math.incrementExact(version.versionNo())).orElse(1);
        return versions.insert(new CollectionVersion(null, collection.getId(), next, collection.getTitle(),
                collection.getDescription(), collection.getPinColor(), collection.getPinIcon(),
                VersionSnapshotPolicy.FINGERPRINT_VERSION, fingerprint, OffsetDateTime.now(), snapshotPlaces));
    }
}
