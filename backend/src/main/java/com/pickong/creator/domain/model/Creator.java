package com.pickong.creator.domain.model;

import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_APPROVAL_SOURCE;
import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_SNAPSHOT;

import com.pickong.creator.domain.CreatorDomainException;
import com.pickong.creator.domain.vo.CreatorStatus;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 회원당 하나의 현재 크리에이터 자격. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class Creator {

    private final Long id;
    private final Long userId;
    private final Long approvedApplicationId;
    private final Long gradeId;
    private final CreatorStatus status;
    private final OffsetDateTime approvedAt;
    private final OffsetDateTime suspendedAt;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    /** 승인한 신청으로 자격을 만듭니다. 등급은 저장 전에 {@link #withInitialGrade}로 한 번만 연결합니다. */
    public static Creator fromApprovedApplication(CreatorApplication application) {
        if (application == null) {
            throw new CreatorDomainException(INVALID_APPROVAL_SOURCE, "승인 원본 신청이 필요합니다.");
        }
        application.requireApprovalSource();
        OffsetDateTime approvedAt = application.getReviewedAt();
        return new Creator(null, application.getUserId(), application.getId(), null, CreatorStatus.APPROVED,
                approvedAt, null, approvedAt, approvedAt);
    }

    /** 아직 저장하지 않은 신규 자격에만 최초 등급을 넣습니다. 이미 있는 등급은 바꾸지 않습니다. */
    public Creator withInitialGrade(long gradeId) {
        if (id != null || this.gradeId != null || gradeId <= 0) {
            throw new CreatorDomainException(INVALID_APPROVAL_SOURCE, "신규 자격에만 최초 등급을 연결할 수 있습니다.");
        }
        return new Creator(null, userId, approvedApplicationId, gradeId, status,
                approvedAt, suspendedAt, createdAt, updatedAt);
    }

    public static Creator restore(Long id, Long userId, Long approvedApplicationId, Long gradeId, CreatorStatus status,
            OffsetDateTime approvedAt, OffsetDateTime suspendedAt, OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        if (id == null || id <= 0 || userId == null || userId <= 0
                || approvedApplicationId == null || approvedApplicationId <= 0
                || (gradeId != null && gradeId <= 0) || status == null
                || approvedAt == null || createdAt == null || updatedAt == null) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 크리에이터 자격 정보가 올바르지 않습니다.");
        }
        return new Creator(id, userId, approvedApplicationId, gradeId, status,
                approvedAt, suspendedAt, createdAt, updatedAt);
    }

    /** 승인된 자격의 등급만 바꿉니다. 승인 상태와 승인 시각은 유지합니다. */
    public Creator assignGrade(long gradeId, OffsetDateTime updatedAt) {
        if (id == null || status != CreatorStatus.APPROVED || gradeId <= 0 || updatedAt == null) {
            throw new CreatorDomainException(INVALID_APPROVAL_SOURCE, "승인된 크리에이터에게만 등급을 부여할 수 있습니다.");
        }
        return new Creator(id, userId, approvedApplicationId, gradeId, status,
                approvedAt, suspendedAt, createdAt, updatedAt);
    }
}
