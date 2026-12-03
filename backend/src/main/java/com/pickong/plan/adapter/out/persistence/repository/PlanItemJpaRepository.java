package com.pickong.plan.adapter.out.persistence.repository;

import com.pickong.plan.adapter.out.persistence.entity.PlanItemJpaEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PlanItemJpaRepository extends JpaRepository<PlanItemJpaEntity, Long> {

    List<PlanItemJpaEntity> findByPlanIdOrderBySortOrderAscIdAsc(Long planId);

    /**
     * 남길 항목(keepIds) 말고 모두 지웁니다. 바로 실행되는 DELETE라, 같은 요청에서 뺐다가 다시 넣은 장소를
     * INSERT할 때 UNIQUE(plan_id, place_id)에 걸리지 않습니다 (JPA는 flush할 때 INSERT를 DELETE보다 먼저 보냄).
     */
    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM PlanItemJpaEntity i WHERE i.planId = :planId AND i.id NOT IN :keepIds")
    int deleteOthers(@Param("planId") Long planId, @Param("keepIds") Collection<Long> keepIds);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM PlanItemJpaEntity i WHERE i.planId = :planId")
    int deleteAllOfPlan(@Param("planId") Long planId);
}
