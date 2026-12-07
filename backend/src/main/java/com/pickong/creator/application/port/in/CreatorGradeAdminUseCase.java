package com.pickong.creator.application.port.in;

import com.pickong.creator.application.dto.CreatorGradeAssignment;
import com.pickong.creator.application.dto.CreatorGradeView;
import java.math.BigDecimal;
import java.util.List;

public interface CreatorGradeAdminUseCase {
    List<CreatorGradeView> grades(long adminId);

    CreatorGradeView createGrade(long adminId, String name, BigDecimal feeRate);

    CreatorGradeView changeFeeRate(long adminId, long gradeId, BigDecimal feeRate);

    CreatorGradeAssignment assignment(long adminId, long userId);

    CreatorGradeAssignment assignGrade(long adminId, long userId, long gradeId);
}
