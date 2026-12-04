package com.pickong.collection.adapter.out.persistence.repository;

import com.pickong.collection.adapter.out.persistence.entity.CollectionJpaEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CollectionJpaRepository extends JpaRepository<CollectionJpaEntity, Long> {

    /** 삭제되지 않은 컬렉션을 행 잠금(SELECT … FOR UPDATE)과 함께 읽음. 수정 · 삭제가 서로 덮어쓰지 않게 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CollectionJpaEntity c WHERE c.publicId = :publicId AND c.deletedAt IS NULL")
    Optional<CollectionJpaEntity> findActiveForUpdate(@Param("publicId") UUID publicId);

    @Query("SELECT c FROM CollectionJpaEntity c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<CollectionJpaEntity> findActiveById(@Param("id") long id);

    @Query("SELECT c.publicId FROM CollectionJpaEntity c WHERE c.id = :id")
    Optional<UUID> findPublicIdById(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CollectionJpaEntity c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<CollectionJpaEntity> findActiveByIdForUpdate(@Param("id") long id);
}
