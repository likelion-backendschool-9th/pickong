package com.pickong.creator.adapter.out.persistence.entity;

import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.vo.CreatorStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "creators")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreatorJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private Long userId;

    // V39의 복합 FK는 두 ID 컬럼의 조합으로 검사합니다.
    @Column(nullable = false, updatable = false)
    private Long approvedApplicationId;

    private Long gradeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CreatorStatus status;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime approvedAt;

    private OffsetDateTime suspendedAt;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    public static CreatorJpaEntity from(Creator creator) {
        CreatorJpaEntity entity = new CreatorJpaEntity();
        entity.id = creator.getId();
        entity.userId = creator.getUserId();
        entity.approvedApplicationId = creator.getApprovedApplicationId();
        entity.gradeId = creator.getGradeId();
        entity.status = creator.getStatus();
        entity.approvedAt = creator.getApprovedAt();
        entity.suspendedAt = creator.getSuspendedAt();
        entity.createdAt = creator.getCreatedAt();
        entity.updatedAt = creator.getUpdatedAt();
        return entity;
    }

    public Creator toDomain() {
        return Creator.restore(id, userId, approvedApplicationId, gradeId, status,
                approvedAt, suspendedAt, createdAt, updatedAt);
    }

    public void changeGrade(Long gradeId, OffsetDateTime updatedAt) {
        this.gradeId = gradeId;
        this.updatedAt = updatedAt;
    }
}
