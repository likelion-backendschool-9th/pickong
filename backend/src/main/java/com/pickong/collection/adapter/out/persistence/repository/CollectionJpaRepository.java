package com.pickong.collection.adapter.out.persistence.repository;

import com.pickong.collection.adapter.out.persistence.entity.CollectionJpaEntity;
import jakarta.persistence.LockModeType;
import java.util.List;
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

    /** 탈퇴 정리용: 회원의 삭제되지 않은 컬렉션을 모두 id 순으로 잠가 읽음 (여러 행을 같은 순서로 잠가 교착 방지) */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CollectionJpaEntity c WHERE c.ownerId = :ownerId AND c.deletedAt IS NULL ORDER BY c.id")
    List<CollectionJpaEntity> findAllActiveByOwnerForUpdate(@Param("ownerId") long ownerId);

    @Query("SELECT c FROM CollectionJpaEntity c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<CollectionJpaEntity> findActiveById(@Param("id") long id);

    @Query("SELECT c.publicId FROM CollectionJpaEntity c WHERE c.id = :id")
    Optional<UUID> findPublicIdById(@Param("id") long id);

    /** 삭제 여부와 관계없이 관리자 숨김인지. 행이 없으면 false */
    @Query("SELECT COUNT(c) > 0 FROM CollectionJpaEntity c WHERE c.id = :id AND c.hiddenAt IS NOT NULL")
    boolean isHiddenById(@Param("id") long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT c FROM CollectionJpaEntity c WHERE c.id = :id AND c.deletedAt IS NULL")
    Optional<CollectionJpaEntity> findActiveByIdForUpdate(@Param("id") long id);
}
