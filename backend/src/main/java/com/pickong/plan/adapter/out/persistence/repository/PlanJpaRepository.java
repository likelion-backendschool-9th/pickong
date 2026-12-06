package com.pickong.plan.adapter.out.persistence.repository;

import com.pickong.plan.adapter.out.persistence.entity.PlanJpaEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanJpaRepository extends JpaRepository<PlanJpaEntity, Long> {

    /** 행 잠금(SELECT … FOR UPDATE)과 함께 읽음. 고치기 · 삭제 · 방문 기록이 서로 덮어쓰지 않게 */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PlanJpaEntity p WHERE p.publicId = :publicId")
    Optional<PlanJpaEntity> findForUpdate(@Param("publicId") UUID publicId);

    /** 장소(plan_items)는 DB의 ON DELETE CASCADE로 함께 지워집니다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PlanJpaEntity p WHERE p.id = :id")
    int deletePlan(@Param("id") Long id);

    /** 회원의 일정 전부. 장소는 ON DELETE CASCADE로 함께 지워집니다. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM PlanJpaEntity p WHERE p.userId = :userId")
    int deleteAllByUser(@Param("userId") Long userId);
}
