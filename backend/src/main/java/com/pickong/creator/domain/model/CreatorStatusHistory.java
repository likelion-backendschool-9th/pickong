package com.pickong.creator.domain.model;

import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_APPROVAL_SOURCE;
import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_SNAPSHOT;

import com.pickong.creator.domain.CreatorDomainException;
import com.pickong.creator.domain.vo.CreatorStatus;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** 현재 자격의 변경 이력. 신청 반려는 신청 회차에 남습니다. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class CreatorStatusHistory {

    private final Long id;
    private final Long creatorId;
    private final CreatorStatus status;
    private final Long changedBy;
    private final Long applicationId;
    private final OffsetDateTime changedAt;
    private final String reason;

    /** 자격을 저장해 내부 ID를 받은 뒤 승인 원본에 기록된 심사 정보로 최초 이력을 만듭니다. */
    public static CreatorStatusHistory initialApproval(Creator creator, CreatorApplication application) {
        if (creator == null || application == null) {
            throw new CreatorDomainException(INVALID_APPROVAL_SOURCE, "저장된 자격과 승인 원본 신청이 필요합니다.");
        }
        application.requireApprovalSource();
        if (creator.getId() == null || creator.getStatus() != CreatorStatus.APPROVED
                || !creator.getUserId().equals(application.getUserId())
                || !creator.getApprovedApplicationId().equals(application.getId())
                || !creator.getApprovedAt().isEqual(application.getReviewedAt())) {
            throw new CreatorDomainException(INVALID_APPROVAL_SOURCE, "크리에이터 자격과 승인 원본 신청이 일치하지 않습니다.");
        }
        return new CreatorStatusHistory(null, creator.getId(), CreatorStatus.APPROVED,
                application.getReviewerAdminId(), application.getId(), application.getReviewedAt(), null);
    }

    public static CreatorStatusHistory restore(Long id, Long creatorId, CreatorStatus status, Long changedBy,
            Long applicationId, OffsetDateTime changedAt, String reason) {
        if (id == null || id <= 0 || creatorId == null || creatorId <= 0 || status == null
                || changedBy == null || changedBy <= 0 || (applicationId != null && applicationId <= 0)
                || changedAt == null) {
            throw new CreatorDomainException(INVALID_SNAPSHOT, "저장된 자격 이력의 식별자, 상태 또는 시각이 올바르지 않습니다.");
        }
        return new CreatorStatusHistory(id, creatorId, status, changedBy, applicationId, changedAt, reason);
    }
}
