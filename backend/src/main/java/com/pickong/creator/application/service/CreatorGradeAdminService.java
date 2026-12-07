package com.pickong.creator.application.service;

import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_FEE_RATE;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_GRADE_NAME_TAKEN;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_GRADE_NOT_ASSIGNABLE;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_GRADE_NOT_FOUND;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_NOT_FOUND;
import static com.pickong.creator.domain.CreatorErrorCode.INVALID_CREATOR_FEE_RATE;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminCreatorAccessUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.dto.CreatorGradeAssignment;
import com.pickong.creator.application.dto.CreatorGradeView;
import com.pickong.creator.application.port.in.CreatorGradeAdminUseCase;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.domain.CreatorDomainException;
import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.vo.CreatorStatus;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreatorGradeAdminService implements CreatorGradeAdminUseCase {

    private final CreatorQualificationPersistencePort qualifications;
    private final UserStatusUseCase users;
    private final AdminCreatorAccessUseCase admins;
    private final AdminActionLogUseCase logs;
    private final Clock clock;

    public CreatorGradeAdminService(CreatorQualificationPersistencePort qualifications, UserStatusUseCase users,
            AdminCreatorAccessUseCase admins, AdminActionLogUseCase logs, Clock clock) {
        this.qualifications = qualifications;
        this.users = users;
        this.admins = admins;
        this.logs = logs;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CreatorGradeView> grades(long adminId) {
        requireReviewer(adminId);
        return qualifications.findGrades().stream().map(CreatorGradeView::from).toList();
    }

    @Override
    @Transactional
    public CreatorGradeView createGrade(long adminId, String name, BigDecimal feeRate) {
        requireReviewer(adminId);
        if (!admins.lockCreatorGradeDefinitionAccess(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        OffsetDateTime createdAt = now();
        CreatorGrade grade = createdGrade(name, feeRate, createdAt);
        try {
            grade = qualifications.insertGrade(grade);
        } catch (DataIntegrityViolationException exception) {
            throw new BusinessException(CREATOR_GRADE_NAME_TAKEN);
        }
        logs.record(new AdminActionLogEntry(adminId, "CREATE_CREATOR_GRADE", "CREATOR_GRADE", grade.getId(),
                null, null, null, createdAt));
        return CreatorGradeView.from(grade);
    }

    @Override
    @Transactional
    public CreatorGradeView changeFeeRate(long adminId, long gradeId, BigDecimal feeRate) {
        requireReviewer(adminId);
        if (gradeId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        if (!admins.lockCreatorGradeDefinitionAccess(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        CreatorGrade current = qualifications.findGrade(gradeId)
                .orElseThrow(() -> new BusinessException(CREATOR_GRADE_NOT_FOUND));
        CreatorGrade changed = feeChange(current, feeRate);
        changed = qualifications.updateFeeRate(changed);
        logs.record(new AdminActionLogEntry(adminId, "CHANGE_CREATOR_GRADE_FEE", "CREATOR_GRADE", changed.getId(),
                null, null, null, now()));
        return CreatorGradeView.from(changed);
    }

    @Override
    @Transactional(readOnly = true)
    public CreatorGradeAssignment assignment(long adminId, long userId) {
        requireReviewer(adminId);
        if (userId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        Creator creator = qualifications.findByUserId(userId)
                .orElseThrow(() -> new BusinessException(CREATOR_NOT_FOUND));
        return CreatorGradeAssignment.of(creator, feeOf(creator));
    }

    @Override
    @Transactional
    public CreatorGradeAssignment assignGrade(long adminId, long userId, long gradeId) {
        requireReviewer(adminId);
        if (userId <= 0 || gradeId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        if (!users.isActiveForUpdate(userId)) {
            throw new BusinessException(CREATOR_GRADE_NOT_ASSIGNABLE);
        }
        if (!admins.lockCreatorReviewAccess(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        Creator creator = qualifications.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BusinessException(CREATOR_NOT_FOUND));
        if (creator.getStatus() != CreatorStatus.APPROVED) {
            throw new BusinessException(CREATOR_GRADE_NOT_ASSIGNABLE);
        }
        CreatorGrade grade = qualifications.findGrade(gradeId)
                .orElseThrow(() -> new BusinessException(CREATOR_GRADE_NOT_FOUND));
        OffsetDateTime updatedAt = now();
        Creator assigned = qualifications.updateGrade(creator.assignGrade(grade.getId(), updatedAt));
        logs.record(new AdminActionLogEntry(adminId, "ASSIGN_CREATOR_GRADE", "CREATOR", assigned.getId(),
                null, null, null, updatedAt));
        return CreatorGradeAssignment.of(assigned, grade.getFeeRate());
    }

    private void requireReviewer(long adminId) {
        if (!admins.canReviewCreatorApplications(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    private BigDecimal feeOf(Creator creator) {
        Long gradeId = creator.getGradeId();
        if (gradeId == null) {
            return null;
        }
        return qualifications.findGrade(gradeId).map(CreatorGrade::getFeeRate).orElse(null);
    }

    private static CreatorGrade createdGrade(String name, BigDecimal feeRate, OffsetDateTime createdAt) {
        try {
            return CreatorGrade.create(name, feeRate, createdAt);
        } catch (CreatorDomainException exception) {
            if (exception.getReason() == INVALID_FEE_RATE) {
                throw new BusinessException(INVALID_CREATOR_FEE_RATE);
            }
            throw exception;
        }
    }

    private static CreatorGrade feeChange(CreatorGrade current, BigDecimal feeRate) {
        try {
            return current.changeFeeRate(feeRate);
        } catch (CreatorDomainException exception) {
            if (exception.getReason() == INVALID_FEE_RATE) {
                throw new BusinessException(INVALID_CREATOR_FEE_RATE);
            }
            throw exception;
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
