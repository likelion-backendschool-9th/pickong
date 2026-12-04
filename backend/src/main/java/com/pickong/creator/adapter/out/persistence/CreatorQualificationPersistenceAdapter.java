package com.pickong.creator.adapter.out.persistence;

import com.pickong.creator.adapter.out.persistence.entity.CreatorGradeJpaEntity;
import com.pickong.creator.adapter.out.persistence.entity.CreatorJpaEntity;
import com.pickong.creator.adapter.out.persistence.entity.CreatorStatusHistoryJpaEntity;
import com.pickong.creator.adapter.out.persistence.repository.CreatorGradeJpaRepository;
import com.pickong.creator.adapter.out.persistence.repository.CreatorJpaRepository;
import com.pickong.creator.adapter.out.persistence.repository.CreatorStatusHistoryJpaRepository;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.model.CreatorStatusHistory;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class CreatorQualificationPersistenceAdapter implements CreatorQualificationPersistencePort {

    private final CreatorJpaRepository creators;
    private final CreatorStatusHistoryJpaRepository histories;
    private final CreatorGradeJpaRepository grades;

    @Override
    public boolean existsByUserId(long userId) {
        return creators.existsByUserId(userId);
    }

    @Override
    public Optional<Creator> findByUserId(long userId) {
        return creators.findByUserId(userId).map(CreatorJpaEntity::toDomain);
    }

    @Override
    public Optional<Creator> findByUserIdForUpdate(long userId) {
        return creators.findByUserIdForUpdate(userId).map(CreatorJpaEntity::toDomain);
    }

    @Override
    public Optional<Creator> findById(long id) {
        return creators.findById(id).map(CreatorJpaEntity::toDomain);
    }

    @Override
    public Optional<Creator> findByApprovedApplicationId(long applicationId) {
        return creators.findByApprovedApplicationId(applicationId).map(CreatorJpaEntity::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Creator insert(Creator creator) {
        if (creator.getId() != null) {
            throw new IllegalArgumentException("신규 자격만 추가할 수 있습니다.");
        }
        return creators.saveAndFlush(CreatorJpaEntity.from(creator)).toDomain();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CreatorStatusHistory appendHistory(CreatorStatusHistory history) {
        if (history.getId() != null) {
            throw new IllegalArgumentException("신규 자격 이력만 추가할 수 있습니다.");
        }
        return histories.saveAndFlush(CreatorStatusHistoryJpaEntity.from(history)).toDomain();
    }

    @Override
    public List<CreatorStatusHistory> findHistory(long creatorId) {
        return histories.findAllByCreatorIdOrderByChangedAtDescIdDesc(creatorId).stream()
                .map(CreatorStatusHistoryJpaEntity::toDomain).toList();
    }

    @Override
    public Optional<CreatorGrade> findGrade(long gradeId) {
        return grades.findById(gradeId).map(CreatorGradeJpaEntity::toDomain);
    }
}
