package com.pickong.media.adapter.out.persistence;

import com.pickong.media.adapter.out.persistence.entity.MediaFileJpaEntity;
import com.pickong.media.adapter.out.persistence.repository.MediaFileJpaRepository;
import com.pickong.media.application.port.out.MediaPersistencePort;
import com.pickong.media.domain.model.MediaFile;
import com.pickong.media.domain.vo.MediaPurpose;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaMediaFileAdapter implements MediaPersistencePort {

    private final MediaFileJpaRepository mediaFileJpaRepository;
    private final EntityManager entityManager;

    /** 발급 잠금의 키 공간 (pg_advisory_xact_lock의 첫 번째 값) */
    private static final int UPLOAD_LOCK_SPACE = 354;

    public JpaMediaFileAdapter(MediaFileJpaRepository mediaFileJpaRepository, EntityManager entityManager) {
        this.mediaFileJpaRepository = mediaFileJpaRepository;
        this.entityManager = entityManager;
    }

    @Override
    public MediaFile save(MediaFile media) {
        return mediaFileJpaRepository.save(MediaFileJpaEntity.from(media)).toDomain();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void lockUploadsOf(Long userId) {
        entityManager.createNativeQuery("SELECT 1 FROM (SELECT pg_advisory_xact_lock(:space, :key)) AS locked")
                .setParameter("space", UPLOAD_LOCK_SPACE)
                .setParameter("key", Long.hashCode(userId))
                .getSingleResult();
    }

    @Override
    public long countIssuedSince(Long userId, OffsetDateTime since) {
        Number count = (Number) entityManager.createNativeQuery(
                        "SELECT count(*) FROM media_upload_issues WHERE user_id = :userId AND issued_at >= :since")
                .setParameter("userId", userId)
                .setParameter("since", since)
                .getSingleResult();
        return count.longValue();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordIssue(Long userId, OffsetDateTime issuedAt) {
        entityManager.createNativeQuery("INSERT INTO media_upload_issues (user_id, issued_at) VALUES (:userId, :issuedAt)")
                .setParameter("userId", userId)
                .setParameter("issuedAt", issuedAt)
                .executeUpdate();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void forgetIssuesBefore(Long userId, OffsetDateTime before) {
        entityManager.createNativeQuery("DELETE FROM media_upload_issues WHERE user_id = :userId AND issued_at < :before")
                .setParameter("userId", userId)
                .setParameter("before", before)
                .executeUpdate();
    }

    @Override
    public void delete(MediaFile media) {
        mediaFileJpaRepository.deleteById(media.getId());
    }

    @Override
    public Optional<MediaFile> findById(Long mediaId) {
        return mediaFileJpaRepository.findById(mediaId).map(MediaFileJpaEntity::toDomain);
    }

    // 잠금은 트랜잭션 안에서만 의미가 있어서 서비스 트랜잭션이 없으면 바로 오류를 냄
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<MediaFile> findByIdForUpdate(Long mediaId) {
        return mediaFileJpaRepository.findByIdForUpdate(mediaId).map(this::refreshed);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public List<MediaFile> findAllByIdsForUpdate(Collection<Long> mediaIds) {
        return mediaFileJpaRepository.findAllByIdInForUpdate(mediaIds).stream().map(this::refreshed).toList();
    }

    @Override
    public Optional<MediaFile> findAdminPlaceImage(long mediaId, long adminId) {
        return mediaFileJpaRepository.findByIdAndAdminIdAndPurpose(mediaId, adminId, MediaPurpose.ADMIN_PLACE_IMAGE.name())
                .map(MediaFileJpaEntity::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<MediaFile> findAdminPlaceImageForUpdate(long mediaId, long adminId) {
        return mediaFileJpaRepository.findAdminByIdForUpdate(mediaId, adminId, MediaPurpose.ADMIN_PLACE_IMAGE.name())
                .map(this::refreshed);
    }

    /**
     * 잠근 뒤 DB 최신 값으로 다시 채움 (#363)
     * OSIV로 요청 하나가 EntityManager를 공유하면, 앞서 잠그지 않고 읽은 엔티티가 관리 상태로 남아
     * 잠금 조회가 행만 잠그고 옛 값을 그대로 돌려줌. 그 사이 다른 요청이 커밋한 상태를 놓치지 않게 함
     */
    private MediaFile refreshed(MediaFileJpaEntity entity) {
        entityManager.refresh(entity);
        return entity.toDomain();
    }
}
