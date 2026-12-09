package com.pickong.plan.adapter.out.persistence.entity;

import com.pickong.plan.domain.model.Plan;
import com.pickong.plan.domain.model.PlanItem;
import com.pickong.plan.domain.vo.PlanStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** plans 테이블 (V55). 장소(plan_items)는 PlanItemJpaEntity로 따로 다룹니다. */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "plans")
public class PlanJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "public_id", nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "plan_date", nullable = false)
    private LocalDate planDate;

    @Column(name = "region")
    private String region;

    @Column(name = "memo")
    private String memo;

    /** PLANNING · UPCOMING · DONE (ck_plans_status) */
    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "date_changed_at")
    private OffsetDateTime dateChangedAt;

    public static PlanJpaEntity from(Plan plan) {
        PlanJpaEntity entity = new PlanJpaEntity();
        entity.id = plan.getId();
        entity.publicId = plan.getPublicId();
        entity.userId = plan.getUserId();
        entity.createdAt = plan.getCreatedAt();
        entity.apply(plan);
        return entity;
    }

    /** 바꿀 수 있는 값만 옮깁니다. */
    public void apply(Plan plan) {
        title = plan.getTitle();
        planDate = plan.getPlanDate();
        region = plan.getRegion();
        memo = plan.getMemo();
        status = plan.getStatus().name();
        updatedAt = plan.getUpdatedAt();
        dateChangedAt = plan.getDateChangedAt();
    }

    public Plan toDomain(List<PlanItem> items) {
        return Plan.builder()
                .id(id)
                .publicId(publicId)
                .userId(userId)
                .title(title)
                .planDate(planDate)
                .region(region)
                .memo(memo)
                .status(PlanStatus.valueOf(status))
                .createdAt(createdAt)
                .updatedAt(updatedAt)
                .dateChangedAt(dateChangedAt)
                .items(new ArrayList<>(items))
                .build();
    }
}
