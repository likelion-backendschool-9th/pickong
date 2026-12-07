package com.pickong.creator.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminCreatorAccessUseCase;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.domain.CreatorErrorCode;
import com.pickong.creator.domain.model.Creator;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.vo.CreatorStatus;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class CreatorGradeAdminServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-04T09:00:00+09:00");
    private static final long ADMIN_ID = 8L;
    private static final long USER_ID = 3L;

    @Mock CreatorQualificationPersistencePort qualifications;
    @Mock UserStatusUseCase users;
    @Mock AdminCreatorAccessUseCase admins;
    @Mock AdminActionLogUseCase logs;

    private CreatorGradeAdminService service() {
        return new CreatorGradeAdminService(qualifications, users, admins, logs,
                Clock.fixed(NOW.toInstant(), NOW.getOffset()));
    }

    @Test
    void listsGradesForAReviewer() {
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        given(qualifications.findGrades()).willReturn(List.of(CreatorGrade.restore(1L, "기본", new BigDecimal("0.30"), NOW)));

        var grades = service().grades(ADMIN_ID);

        assertThat(grades).singleElement().satisfies(grade -> {
            assertThat(grade.id()).isEqualTo(1L);
            assertThat(grade.feeRate()).isEqualByComparingTo("0.30");
        });
    }

    @Test
    void rejectsGradeManagementWithoutReviewPermission() {
        assertThatThrownBy(() -> service().grades(ADMIN_ID))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service().createGrade(ADMIN_ID, "기본", new BigDecimal("0.30")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service().assignGrade(ADMIN_ID, USER_ID, 1L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        verifyNoInteractions(qualifications, users, logs);
    }

    @Test
    void createsAGradeWithTheRequestedFee() {
        allowGradeDefinition();
        given(qualifications.insertGrade(any())).willAnswer(invocation -> {
            CreatorGrade grade = invocation.getArgument(0);
            return CreatorGrade.restore(4L, grade.getName(), grade.getFeeRate(), grade.getCreatedAt());
        });

        var created = service().createGrade(ADMIN_ID, "기본", new BigDecimal("0.30"));

        assertThat(created.feeRate()).isEqualByComparingTo("0.30");
        assertThat(created.name()).isEqualTo("기본");
        verify(logs).record(any());
    }

    @Test
    void rejectsADuplicateGradeName() {
        allowGradeDefinition();
        given(qualifications.insertGrade(any())).willThrow(new DataIntegrityViolationException("duplicate"));

        assertThatThrownBy(() -> service().createGrade(ADMIN_ID, "기본", new BigDecimal("0.30")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.CREATOR_GRADE_NAME_TAKEN));
        verify(logs, never()).record(any());
    }

    @Test
    void rejectsFeeRatesOutsideTheDatabaseRangeOrMissingPrecision() {
        allowGradeDefinition();
        assertThatThrownBy(() -> service().createGrade(ADMIN_ID, "기본", new BigDecimal("-0.01")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.INVALID_CREATOR_FEE_RATE));
        assertThatThrownBy(() -> service().createGrade(ADMIN_ID, "기본", new BigDecimal("1.01")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.INVALID_CREATOR_FEE_RATE));
        verify(qualifications, never()).insertGrade(any());
    }

    @Test
    void changesOnlyTheFeeRate() {
        allowGradeDefinition();
        var current = CreatorGrade.restore(4L, "기본", new BigDecimal("0.30"), NOW.minusDays(1));
        given(qualifications.findGrade(4L)).willReturn(Optional.of(current));
        given(qualifications.updateFeeRate(any())).willAnswer(invocation -> invocation.getArgument(0));

        var changed = service().changeFeeRate(ADMIN_ID, 4L, new BigDecimal("0.25"));

        assertThat(changed.name()).isEqualTo("기본");
        assertThat(changed.feeRate()).isEqualByComparingTo("0.25");
        assertThat(changed.createdAt()).isEqualTo(NOW.minusDays(1));
    }

    @Test
    void assignsAGradeToAnApprovedActiveCreatorAndKeepsApproval() {
        allowReview();
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(approvedCreator(null)));
        given(qualifications.findGrade(4L)).willReturn(Optional.of(CreatorGrade.restore(4L, "기본", new BigDecimal("0.30"), NOW)));
        given(qualifications.updateGrade(any())).willAnswer(invocation -> invocation.getArgument(0));

        var assignment = service().assignGrade(ADMIN_ID, USER_ID, 4L);

        assertThat(assignment.status()).isEqualTo(CreatorStatus.APPROVED);
        assertThat(assignment.gradeId()).isEqualTo(4L);
        assertThat(assignment.feeRate()).isEqualByComparingTo("0.30");
        assertThat(assignment.creatorId()).isEqualTo(31L);
    }

    @Test
    void replacesAnExistingGrade() {
        allowReview();
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(approvedCreator(2L)));
        given(qualifications.findGrade(4L)).willReturn(Optional.of(CreatorGrade.restore(4L, "상위", new BigDecimal("0.20"), NOW)));
        given(qualifications.updateGrade(any())).willAnswer(invocation -> invocation.getArgument(0));

        assertThat(service().assignGrade(ADMIN_ID, USER_ID, 4L).gradeId()).isEqualTo(4L);
    }

    @Test
    void rejectsAssignmentWhenTheMemberIsInactiveOrTheCreatorIsNotApproved() {
        allowReview();
        given(users.isActiveForUpdate(USER_ID)).willReturn(false);
        assertThatThrownBy(() -> service().assignGrade(ADMIN_ID, USER_ID, 4L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.CREATOR_GRADE_NOT_ASSIGNABLE));

        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(
                Creator.restore(31L, USER_ID, 9L, null, CreatorStatus.SUSPENDED, NOW, NOW, NOW, NOW)));
        assertThatThrownBy(() -> service().assignGrade(ADMIN_ID, USER_ID, 4L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.CREATOR_GRADE_NOT_ASSIGNABLE));
        verify(qualifications, never()).updateGrade(any());
    }

    @Test
    void rejectsAMissingCreatorOrGrade() {
        allowReview();
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.empty());
        assertThatThrownBy(() -> service().assignGrade(ADMIN_ID, USER_ID, 4L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.CREATOR_NOT_FOUND));

        given(qualifications.findByUserIdForUpdate(USER_ID)).willReturn(Optional.of(approvedCreator(null)));
        given(qualifications.findGrade(4L)).willReturn(Optional.empty());
        assertThatThrownBy(() -> service().assignGrade(ADMIN_ID, USER_ID, 4L))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.CREATOR_GRADE_NOT_FOUND));
    }

    @Test
    void readsTheCurrentGradeWithoutInventingAFee() {
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        given(qualifications.findByUserId(USER_ID)).willReturn(Optional.of(approvedCreator(null)));

        var assignment = service().assignment(ADMIN_ID, USER_ID);

        assertThat(assignment.gradeId()).isNull();
        assertThat(assignment.feeRate()).isNull();
        assertThat(assignment.status()).isEqualTo(CreatorStatus.APPROVED);
    }

    private void allowReview() {
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        given(admins.lockCreatorReviewAccess(ADMIN_ID)).willReturn(true);
    }

    /** 등급 정의 생성 · 수수료 변경은 최고 관리자 잠금 확인을 씁니다 */
    private void allowGradeDefinition() {
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        given(admins.lockCreatorGradeDefinitionAccess(ADMIN_ID)).willReturn(true);
    }

    @Test
    /** 관리자(심사 권한만)는 등급을 부여할 수 있지만 등급 정의는 만들거나 바꿀 수 없다 (#502) */
    void onlySuperAdminDefinesGrades() {
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        given(admins.lockCreatorGradeDefinitionAccess(ADMIN_ID)).willReturn(false);

        assertThatThrownBy(() -> service().createGrade(ADMIN_ID, "기본", new BigDecimal("0.30")))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        assertThatThrownBy(() -> service().changeFeeRate(ADMIN_ID, 4L, new BigDecimal("0.25")))
                .isInstanceOfSatisfying(BusinessException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
    }

    private static Creator approvedCreator(Long gradeId) {
        return Creator.restore(31L, USER_ID, 9L, gradeId, CreatorStatus.APPROVED, NOW, null, NOW, NOW);
    }
}
