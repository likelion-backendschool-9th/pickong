package com.pickong.creator.application.port.out;

import com.pickong.creator.domain.model.CreatorApplication;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CreatorApplicationPersistencePort {
    CreatorApplication insert(CreatorApplication application);

    Optional<CreatorApplication> findById(long id);

    Optional<CreatorApplication> findByPublicId(UUID publicId);

    Optional<Long> findUserIdByPublicId(UUID publicId);

    List<CreatorApplication> findHistory(long userId);

    Optional<CreatorApplication> findLatest(long userId);

    boolean hasPending(long userId);

    boolean updatePendingReview(CreatorApplication reviewed);

    void redactByUserId(long userId, OffsetDateTime now);
}
