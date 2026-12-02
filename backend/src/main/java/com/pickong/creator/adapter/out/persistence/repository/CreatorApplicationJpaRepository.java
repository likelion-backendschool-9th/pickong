package com.pickong.creator.adapter.out.persistence.repository;

import com.pickong.creator.adapter.out.persistence.entity.CreatorApplicationJpaEntity;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreatorApplicationJpaRepository extends JpaRepository<CreatorApplicationJpaEntity, Long> {

    Optional<CreatorApplicationJpaEntity> findByPublicId(UUID publicId);

    @Query("select a.userId from CreatorApplicationJpaEntity a where a.publicId = :publicId")
    Optional<Long> findUserIdByPublicId(@Param("publicId") UUID publicId);

    List<CreatorApplicationJpaEntity> findAllByUserIdOrderBySubmittedAtDescIdDesc(long userId);

    Optional<CreatorApplicationJpaEntity> findFirstByUserIdOrderBySubmittedAtDescIdDesc(long userId);

    boolean existsByUserIdAndStatus(long userId, CreatorApplicationStatus status);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE creator_applications
               SET status = :status, reviewer_admin_id = :adminId, reviewed_at = :reviewedAt, rejection_reason = :reason
             WHERE id = :id AND status = 'PENDING' AND redacted_at IS NULL
            """, nativeQuery = true)
    int updatePendingReview(@Param("id") long id, @Param("status") String status, @Param("adminId") long adminId,
            @Param("reviewedAt") OffsetDateTime reviewedAt, @Param("reason") String reason);

    @Modifying(flushAutomatically = true)
    @Query(value = """
            UPDATE creator_applications
               SET category = NULL, intro = NULL, plan = NULL, channel_url = NULL, rejection_reason = NULL,
                   redacted_at = GREATEST(:now, submitted_at, reviewed_at)
             WHERE user_id = :userId AND redacted_at IS NULL
            """, nativeQuery = true)
    int redactByUserId(@Param("userId") long userId, @Param("now") OffsetDateTime now);
}
