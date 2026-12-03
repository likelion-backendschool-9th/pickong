package com.pickong.plan.adapter.out.persistence.entity;

import com.pickong.plan.domain.model.PlanItem;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** plan_items 테이블 (V55). 같은 일정에 같은 장소는 한 번만 (uk_plan_items_plan_place). */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "plan_items")
public class PlanItemJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "plan_id", nullable = false, updatable = false)
    private Long planId;

    @Column(name = "place_id", nullable = false, updatable = false)
    private Long placeId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /** 고정 방문 시간. NULL이면 순서만 정한 곳 */
    @Column(name = "fixed_time")
    private LocalTime fixedTime;

    @Column(name = "is_visited", nullable = false)
    private boolean visited;

    @Column(name = "visited_at")
    private OffsetDateTime visitedAt;

    /** 일정에 없었지만 방문 기록에서 추가한 곳 */
    @Column(name = "is_extra", nullable = false)
    private boolean extra;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    public static PlanItemJpaEntity create(long planId, PlanItem item, OffsetDateTime now) {
        PlanItemJpaEntity entity = new PlanItemJpaEntity();
        entity.planId = planId;
        entity.placeId = item.getPlaceId();
        entity.extra = item.isExtra();
        entity.createdAt = now;
        entity.apply(item, now);
        return entity;
    }

    /** 순서 · 고정 시간 · 방문 여부를 옮깁니다. 값이 바뀐 행만 updated_at을 바꿉니다. */
    public void apply(PlanItem item, OffsetDateTime now) {
        boolean changed = sortOrder != item.getSortOrder() || !Objects.equals(fixedTime, item.getFixedTime())
                || visited != item.isVisited() || !sameInstant(visitedAt, item.getVisitedAt());
        if (!changed && updatedAt != null) {
            return;
        }
        sortOrder = item.getSortOrder();
        fixedTime = item.getFixedTime();
        visited = item.isVisited();
        visitedAt = item.getVisitedAt();
        updatedAt = now;
    }

    /** DB에서 읽은 값은 오프셋이 다를 수 있어 시각으로 비교합니다. */
    private static boolean sameInstant(OffsetDateTime a, OffsetDateTime b) {
        return a == null ? b == null : b != null && a.isEqual(b);
    }

    public PlanItem toDomain() {
        return PlanItem.builder()
                .id(id)
                .placeId(placeId)
                .sortOrder(sortOrder)
                .fixedTime(fixedTime)
                .visited(visited)
                .visitedAt(visitedAt)
                .extra(extra)
                .build();
    }
}
