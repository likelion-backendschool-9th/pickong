package com.pickong.creator.adapter.out.persistence.entity;

import com.pickong.creator.domain.model.CreatorStatusHistory;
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
@Table(name = "creator_status_histories")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreatorStatusHistoryJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, updatable = false)
    private Long creatorId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private CreatorStatus status;

    @Column(nullable = false, updatable = false)
    private Long changedBy;

    @Column(updatable = false)
    private Long applicationId;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime changedAt;

    @Column(columnDefinition = "text", updatable = false)
    private String reason;

    public static CreatorStatusHistoryJpaEntity from(CreatorStatusHistory history) {
        CreatorStatusHistoryJpaEntity entity = new CreatorStatusHistoryJpaEntity();
        entity.id = history.getId();
        entity.creatorId = history.getCreatorId();
        entity.status = history.getStatus();
        entity.changedBy = history.getChangedBy();
        entity.applicationId = history.getApplicationId();
        entity.changedAt = history.getChangedAt();
        entity.reason = history.getReason();
        return entity;
    }

    public CreatorStatusHistory toDomain() {
        return CreatorStatusHistory.restore(id, creatorId, status, changedBy, applicationId, changedAt, reason);
    }
}
