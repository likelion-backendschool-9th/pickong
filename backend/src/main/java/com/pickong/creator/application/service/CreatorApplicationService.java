package com.pickong.creator.application.service;

import static com.pickong.creator.domain.CreatorErrorCode.ALREADY_CREATOR;
import static com.pickong.creator.domain.CreatorErrorCode.ALREADY_PENDING;
import static com.pickong.creator.domain.CreatorErrorCode.ALREADY_REVIEWED;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_APPLICATION_NOT_ALLOWED;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_APPLICATION_NOT_FOUND;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_APPLICATION_NOT_REVIEWABLE;
import static com.pickong.creator.domain.CreatorErrorCode.DEFAULT_CREATOR_GRADE_NOT_FOUND;
import static com.pickong.creator.domain.CreatorErrorCode.PAYOUT_ACCOUNT_NOT_FOUND;
import static com.pickong.creator.domain.CreatorErrorCode.PAYOUT_ACCOUNT_REQUIRED;
import static com.pickong.creator.domain.vo.CreatorApplicationStatus.APPROVED;
import static com.pickong.creator.domain.vo.CreatorApplicationStatus.PENDING;
import static com.pickong.creator.domain.vo.CreatorApplicationStatus.REJECTED;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminCreatorAccessUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.application.dto.CreatorApplicationView;
import com.pickong.creator.application.dto.MyCreatorStatus;
import com.pickong.creator.application.port.in.CreatorReviewUseCase;
import com.pickong.creator.application.port.in.CreatorUseCase;
import com.pickong.creator.application.port.out.AdminCreatorApplicationQueryPort;
import com.pickong.creator.application.port.out.CreatorApplicationPersistencePort;
import com.pickong.creator.application.port.in.PayoutAccountUseCase;
import com.pickong.creator.application.port.in.PayoutAccountUseCase.PayoutAccountView;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.application.port.out.PayoutAccountPersistencePort;
import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.model.CreatorApplication;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.model.CreatorStatusHistory;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreatorApplicationService implements CreatorUseCase, CreatorReviewUseCase {

    private final CreatorApplicationPersistencePort applications;
    private final CreatorQualificationPersistencePort qualifications;
    private final AdminCreatorApplicationQueryPort queries;
    private final UserStatusUseCase users;
    private final AdminCreatorAccessUseCase admins;
    private final AdminActionLogUseCase logs;
    private final PayoutAccountPersistencePort payoutAccounts;
    private final PayoutAccountUseCase payoutAccountView;
    private final Clock clock;

    @Override
    @Transactional
    public CreatorApplicationView apply(long userId, ApplyCommand command) {
        if (userId <= 0 || command == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        if (!users.isActiveForUpdate(userId)) {
            throw new BusinessException(CREATOR_APPLICATION_NOT_ALLOWED);
        }
        if (qualifications.existsByUserId(userId)) {
            throw new BusinessException(ALREADY_CREATOR);
        }
        if (applications.hasPending(userId)) {
            throw new BusinessException(ALREADY_PENDING);
        }
        if (!payoutAccounts.existsByUserId(userId)) {
            throw new BusinessException(PAYOUT_ACCOUNT_REQUIRED);
        }
        CreatorApplication application = CreatorApplication.submit(userId, command.category(), command.intro(),
                command.plan(), command.channelUrl(), now());
        return CreatorApplicationView.from(applications.insert(application));
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public MyCreatorStatus myStatus(long userId) {
        if (userId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        var creator = qualifications.findByUserId(userId);
        var history = applications.findHistory(userId).stream().map(CreatorApplicationView::from).toList();
        BigDecimal feeRate = creator.map(Creator::getGradeId).flatMap(gradeId -> gradeId == null
                ? Optional.empty() : qualifications.findGrade(gradeId)).map(CreatorGrade::getFeeRate).orElse(null);
        return MyCreatorStatus.from(creator.map(Creator::getStatus).orElse(null), history, maskedAccount(userId), feeRate);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AdminCreatorApplicationView> applications(long adminId, ApplicationList list) {
        requireActiveAdmin(adminId);
        if (list == null) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        return queries.findVisible(list == ApplicationList.PENDING ? Set.of(PENDING) : Set.of(APPROVED, REJECTED));
    }

    @Override
    @Transactional(readOnly = true)
    public long pendingCount(long adminId) {
        requireActiveAdmin(adminId);
        return queries.countVisiblePending();
    }

    @Override
    @Transactional
    public CreatorApplicationView review(long adminId, ReviewCommand command) {
        return reviewApplication(adminId, command);
    }

    @Override
    @Transactional
    public AdminCreatorApplicationView reviewWithApplicant(long adminId, ReviewCommand command) {
        var reviewed = reviewApplication(adminId, command);
        return queries.findReviewed(reviewed.publicId())
                .orElseThrow(() -> new IllegalStateException("심사를 마친 신청을 조회할 수 없습니다."));
    }

    private CreatorApplicationView reviewApplication(long adminId, ReviewCommand command) {
        if (!admins.canReviewCreatorApplications(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        if (command == null || command.applicationId() == null || (command.approve() && command.rejectReason() != null)) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        UUID publicId = command.applicationId();
        long userId = applications.findUserIdByPublicId(publicId)
                .orElseThrow(() -> new BusinessException(CREATOR_APPLICATION_NOT_FOUND));

        // 제재·탈퇴와 같은 회원 행을 먼저 잠급니다. 관리자 공유 잠금은 리뷰·감사 FK와 호환됩니다.
        boolean activeMember = users.isActiveForUpdate(userId);
        if (!admins.lockCreatorReviewAccess(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        CreatorApplication current = applications.findByPublicId(publicId)
                .orElseThrow(() -> new BusinessException(CREATOR_APPLICATION_NOT_FOUND));
        requirePendingReview(current);
        if (command.approve() && !payoutAccounts.existsByUserId(userId)) {
            throw new BusinessException(PAYOUT_ACCOUNT_REQUIRED);
        }
        if (!activeMember || qualifications.existsByUserId(userId)) {
            throw new BusinessException(CREATOR_APPLICATION_NOT_REVIEWABLE);
        }

        OffsetDateTime reviewedAt = now();
        CreatorApplication reviewed = command.approve() ? current.approve(adminId, reviewedAt)
                : current.reject(adminId, reviewedAt, command.rejectReason());
        if (!applications.updatePendingReview(reviewed)) {
            CreatorApplication latest = applications.findById(current.getId())
                    .orElseThrow(() -> new BusinessException(CREATOR_APPLICATION_NOT_FOUND));
            requirePendingReview(latest);
            throw new BusinessException(CREATOR_APPLICATION_NOT_REVIEWABLE);
        }

        if (command.approve()) {
            long gradeId = qualifications.findGradeByName(CreatorGrade.DEFAULT_NAME)
                    .orElseThrow(() -> new BusinessException(DEFAULT_CREATOR_GRADE_NOT_FOUND)).getId();
            Creator creator = qualifications.insert(Creator.fromApprovedApplication(reviewed).withInitialGrade(gradeId));
            qualifications.appendHistory(CreatorStatusHistory.initialApproval(creator, reviewed));
        }
        String action = command.approve() ? "APPROVE_CREATOR_APPLICATION" : "REJECT_CREATOR_APPLICATION";
        // 신청에 이미 보관하는 소개·계획·URL·반려 사유 원문을 감사 로그에 복제하지 않습니다.
        logs.record(new AdminActionLogEntry(adminId, action, "CREATOR_APPLICATION", reviewed.getId(),
                null, null, null, reviewedAt));
        return CreatorApplicationView.from(reviewed);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void redactWithdrawnMember(long userId) {
        applications.redactByUserId(userId, now());
    }

    private PayoutAccountView maskedAccount(long userId) {
        try {
            return payoutAccountView.get(userId);
        } catch (BusinessException exception) {
            if (exception.getErrorCode() == PAYOUT_ACCOUNT_NOT_FOUND) {
                return null;
            }
            throw exception;
        }
    }

    private void requireActiveAdmin(long adminId) {
        if (!admins.isActive(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    private static void requirePendingReview(CreatorApplication application) {
        if (application.isRedacted()) {
            throw new BusinessException(CREATOR_APPLICATION_NOT_REVIEWABLE);
        }
        if (application.getStatus() != PENDING) {
            throw new BusinessException(ALREADY_REVIEWED);
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
