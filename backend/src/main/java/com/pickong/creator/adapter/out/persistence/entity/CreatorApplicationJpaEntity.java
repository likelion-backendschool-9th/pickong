package com.pickong.creator.adapter.out.persistence.entity;

import com.pickong.creator.domain.model.CreatorApplication;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "creator_applications")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreatorApplicationJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false)
    private UUID publicId;

    @Column(nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private CreatorApplicationCategory category;

    @Column(columnDefinition = "text")
    private String intro;

    @Column(columnDefinition = "text")
    private String plan;

    @Column(columnDefinition = "text")
    private String channelUrl;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CreatorApplicationStatus status;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime submittedAt;

    private Long reviewerAdminId;
    private OffsetDateTime reviewedAt;

    @Column(columnDefinition = "text")
    private String rejectionReason;

    private OffsetDateTime redactedAt;

    public static CreatorApplicationJpaEntity from(CreatorApplication application) {
        CreatorApplicationJpaEntity entity = new CreatorApplicationJpaEntity();
        entity.id = application.getId();
        entity.publicId = application.getPublicId();
        entity.userId = application.getUserId();
        entity.category = application.getCategory();
        entity.intro = application.getIntro();
        entity.plan = application.getPlan();
        entity.channelUrl = application.getChannelUrl();
        entity.status = application.getStatus();
        entity.submittedAt = application.getSubmittedAt();
        entity.reviewerAdminId = application.getReviewerAdminId();
        entity.reviewedAt = application.getReviewedAt();
        entity.rejectionReason = application.getRejectionReason();
        entity.redactedAt = application.getRedactedAt();
        return entity;
    }

    public CreatorApplication toDomain() {
        return CreatorApplication.restore(id, publicId, userId, category, intro, plan, channelUrl, status,
                submittedAt, reviewerAdminId, reviewedAt, rejectionReason, redactedAt);
    }
}
