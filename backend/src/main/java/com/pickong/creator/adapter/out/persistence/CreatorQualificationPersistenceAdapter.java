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

    @Override
    public Optional<CreatorGrade> findGradeByName(String name) {
        return grades.findByName(name).map(CreatorGradeJpaEntity::toDomain);
    }

    @Override
    public List<CreatorGrade> findGrades() {
        return grades.findAllByOrderByIdAsc().stream().map(CreatorGradeJpaEntity::toDomain).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CreatorGrade insertGrade(CreatorGrade grade) {
        if (grade.getId() != null) {
            throw new IllegalArgumentException("신규 등급만 추가할 수 있습니다.");
        }
        return grades.saveAndFlush(CreatorGradeJpaEntity.from(grade)).toDomain();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public CreatorGrade updateFeeRate(CreatorGrade grade) {
        CreatorGradeJpaEntity entity = grades.findById(grade.getId())
                .orElseThrow(() -> new IllegalStateException("수수료율을 바꿀 등급이 없습니다."));
        entity.changeFeeRate(grade.getFeeRate());
        return grades.saveAndFlush(entity).toDomain();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Creator updateGrade(Creator creator) {
        if (creator.getId() == null) {
            throw new IllegalArgumentException("저장된 크리에이터만 등급을 바꿀 수 있습니다.");
        }
        CreatorJpaEntity entity = creators.findById(creator.getId())
                .orElseThrow(() -> new IllegalStateException("등급을 부여할 크리에이터가 없습니다."));
        entity.changeGrade(creator.getGradeId(), creator.getUpdatedAt());
        return creators.saveAndFlush(entity).toDomain();
    }
}
