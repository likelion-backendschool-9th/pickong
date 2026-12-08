package com.pickong.plan.adapter.out.persistence;

import com.pickong.plan.adapter.out.persistence.entity.PlanItemJpaEntity;
import com.pickong.plan.adapter.out.persistence.entity.PlanJpaEntity;
import com.pickong.plan.adapter.out.persistence.repository.PlanItemJpaRepository;
import com.pickong.plan.adapter.out.persistence.repository.PlanJpaRepository;
import com.pickong.plan.application.port.out.PlanPersistencePort;
import com.pickong.plan.domain.model.Plan;
import com.pickong.plan.domain.model.PlanItem;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** plans · plan_items 쓰기 (JPA). 반영(flush) 뒤 응답용 조회 SQL(PlanQueryAdapter)이 바뀐 값을 읽습니다. */
@Component
public class PlanPersistenceAdapter implements PlanPersistencePort {

    private final PlanJpaRepository plans;
    private final PlanItemJpaRepository items;

    public PlanPersistenceAdapter(PlanJpaRepository plans, PlanItemJpaRepository items) {
        this.plans = plans;
        this.items = items;
    }

    @Override
    public Plan create(Plan plan) {
        PlanJpaEntity saved = plans.saveAndFlush(PlanJpaEntity.from(plan));
        List<PlanItemJpaEntity> savedItems = items.saveAllAndFlush(plan.getItems().stream()
                .map(item -> PlanItemJpaEntity.create(saved.getId(), item, plan.getUpdatedAt()))
                .toList());
        return saved.toDomain(savedItems.stream().map(PlanItemJpaEntity::toDomain).toList());
    }

    @Override
    public Optional<Plan> findForUpdate(UUID publicId) {
        return plans.findForUpdate(publicId).map(plan -> plan.toDomain(
                items.findByPlanIdOrderBySortOrderAscIdAsc(plan.getId()).stream().map(PlanItemJpaEntity::toDomain).toList()));
    }

    /**
     * 잠가 둔 일정(영속성 컨텍스트에 있음)에 바뀐 값을 옮기고, 장소는 ① 빠진 항목 삭제 ② 남은 항목 수정 ③ 새 항목 추가 순서로 반영합니다.
     */
    @Override
    public void update(Plan plan) {
        PlanJpaEntity entity = plans.findById(plan.getId())
                .orElseThrow(() -> new IllegalStateException("잠가 둔 일정이 없습니다: " + plan.getId()));
        entity.apply(plan);

        List<Long> keepIds = plan.getItems().stream().map(PlanItem::getId).filter(Objects::nonNull).toList();
        if (keepIds.isEmpty()) {
            items.deleteAllOfPlan(plan.getId());
        } else {
            items.deleteOthers(plan.getId(), keepIds);
        }
        Map<Long, PlanItemJpaEntity> kept = items.findAllById(keepIds).stream()
                .collect(Collectors.toMap(PlanItemJpaEntity::getId, Function.identity()));
        for (PlanItem item : plan.getItems()) {
            if (item.getId() == null) {
                items.save(PlanItemJpaEntity.create(plan.getId(), item, plan.getUpdatedAt()));
            } else {
                kept.get(item.getId()).apply(item, plan.getUpdatedAt());
            }
        }
        plans.flush();
    }

    @Override
    public void delete(long planId) {
        plans.deletePlan(planId);
    }

    @Override
    public void deleteAllOf(long userId) {
        plans.deleteAllByUser(userId);
    }

    @Override
    public List<UUID> findPlanIdsWithPlace(long placeId) {
        return plans.findPublicIdsWithPlace(placeId);
    }
}
