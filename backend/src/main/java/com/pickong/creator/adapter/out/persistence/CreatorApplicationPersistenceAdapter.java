package com.pickong.creator.adapter.out.persistence;

import com.pickong.common.error.BusinessException;
import com.pickong.creator.adapter.out.persistence.entity.CreatorApplicationJpaEntity;
import com.pickong.creator.adapter.out.persistence.repository.CreatorApplicationJpaRepository;
import com.pickong.creator.application.CreatorErrorCode;
import com.pickong.creator.application.port.out.CreatorApplicationPersistencePort;
import com.pickong.creator.domain.model.CreatorApplication;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CreatorApplicationPersistenceAdapter implements CreatorApplicationPersistencePort {

    private static final String PENDING_USER_UNIQUE = "ux_creator_applications_pending_user";

    private final CreatorApplicationJpaRepository applications;
    private final EntityManager entityManager;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CreatorApplication insert(CreatorApplication application) {
        if (application.getId() != null || application.getStatus() != CreatorApplicationStatus.PENDING
                || application.isRedacted()) {
            throw new IllegalArgumentException("신규 신청만 추가할 수 있습니다.");
        }
        try {
            return toSnapshot(applications.saveAndFlush(CreatorApplicationJpaEntity.from(application)));
        } catch (DataIntegrityViolationException exception) {
            for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
                if (cause instanceof ConstraintViolationException violation
                        && PENDING_USER_UNIQUE.equals(violation.getConstraintName())) {
                    throw new BusinessException(CreatorErrorCode.ALREADY_PENDING);
                }
            }
            throw exception;
        }
    }

    @Override
    public Optional<CreatorApplication> findById(long id) {
        return applications.findById(id).map(this::toSnapshot);
    }

    @Override
    public Optional<CreatorApplication> findByPublicId(UUID publicId) {
        return applications.findByPublicId(publicId).map(this::toSnapshot);
    }

    @Override
    public Optional<Long> findUserIdByPublicId(UUID publicId) {
        return applications.findUserIdByPublicId(publicId);
    }

    @Override
    public List<CreatorApplication> findHistory(long userId) {
        return applications.findAllByUserIdOrderBySubmittedAtDescIdDesc(userId).stream()
                .map(this::toSnapshot).toList();
    }

    @Override
    public Optional<CreatorApplication> findLatest(long userId) {
        return applications.findFirstByUserIdOrderBySubmittedAtDescIdDesc(userId).map(this::toSnapshot);
    }

    @Override
    public boolean hasPending(long userId) {
        return applications.existsByUserIdAndStatus(userId, CreatorApplicationStatus.PENDING);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean updatePendingReview(CreatorApplication reviewed) {
        if (reviewed.getId() == null || reviewed.isRedacted() || reviewed.getStatus() == CreatorApplicationStatus.PENDING) {
            throw new IllegalArgumentException("저장된 신청의 새 심사 결과가 필요합니다.");
        }
        return applications.updatePendingReview(reviewed.getId(), reviewed.getStatus().name(),
                reviewed.getReviewerAdminId(), reviewed.getReviewedAt(), reviewed.getRejectionReason()) == 1;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void redactByUserId(long userId, OffsetDateTime now) {
        applications.redactByUserId(userId, now);
    }

    private CreatorApplication toSnapshot(CreatorApplicationJpaEntity entity) {
        CreatorApplication snapshot = entity.toDomain();
        // 반려·승인과 비식별화는 bulk UPDATE로 저장합니다. 신청 엔티티만 분리해 행을 다시 읽을 때 최신 값을 받습니다.
        if (entityManager.contains(entity)) {
            entityManager.detach(entity);
        }
        return snapshot;
    }
}
