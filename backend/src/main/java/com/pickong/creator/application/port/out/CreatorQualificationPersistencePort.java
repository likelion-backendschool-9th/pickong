package com.pickong.creator.application.port.out;

import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.model.CreatorStatusHistory;
import java.util.List;
import java.util.Optional;

public interface CreatorQualificationPersistencePort {
    boolean existsByUserId(long userId);

    Optional<Creator> findByUserId(long userId);

    Optional<Creator> findByUserIdForUpdate(long userId);

    Optional<Creator> findById(long id);

    Optional<Creator> findByApprovedApplicationId(long applicationId);

    Creator insert(Creator creator);

    CreatorStatusHistory appendHistory(CreatorStatusHistory history);

    List<CreatorStatusHistory> findHistory(long creatorId);

    Optional<CreatorGrade> findGrade(long gradeId);

    Optional<CreatorGrade> findGradeByName(String name);

    List<CreatorGrade> findGrades();

    CreatorGrade insertGrade(CreatorGrade grade);

    CreatorGrade updateFeeRate(CreatorGrade grade);

    Creator updateGrade(Creator creator);
}
