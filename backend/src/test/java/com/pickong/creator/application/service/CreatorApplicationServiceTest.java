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
import com.pickong.creator.domain.CreatorErrorCode;
import com.pickong.creator.application.port.in.CreatorReviewUseCase.ReviewCommand;
import com.pickong.creator.application.port.in.CreatorUseCase.ApplyCommand;
import com.pickong.creator.application.port.out.AdminCreatorApplicationQueryPort;
import com.pickong.creator.application.port.out.CreatorApplicationPersistencePort;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.application.port.in.PayoutAccountUseCase;
import com.pickong.creator.application.port.out.PayoutAccountPersistencePort;
import com.pickong.creator.domain.model.CreatorApplication;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import com.pickong.user.application.port.in.UserStatusUseCase;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CreatorApplicationServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-01T09:00:00+09:00");
    private static final long USER_ID = 1;
    private static final long ADMIN_ID = 2;
    private static final UUID PUBLIC_ID = UUID.fromString("f132290d-671c-4408-a597-922c26629656");

    @Mock CreatorApplicationPersistencePort applications;
    @Mock CreatorQualificationPersistencePort qualifications;
    @Mock AdminCreatorApplicationQueryPort queries;
    @Mock UserStatusUseCase users;
    @Mock AdminCreatorAccessUseCase admins;
    @Mock AdminActionLogUseCase logs;
    @Mock PayoutAccountPersistencePort payoutAccounts;
    @Mock PayoutAccountUseCase payoutAccountView;

    private CreatorApplicationService service() {
        return new CreatorApplicationService(applications, qualifications, queries, users, admins, logs, payoutAccounts,
                payoutAccountView, Clock.fixed(NOW.toInstant(), NOW.getOffset()));
    }

    @Test
    void rejectsNonActiveAccountBeforeAccessingCreatorRows() {
        assertThatThrownBy(() -> service().apply(USER_ID, new ApplyCommand("CAFE", "about the creator", "plan", null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.CREATOR_APPLICATION_NOT_ALLOWED));
        verifyNoInteractions(applications, qualifications);
    }

    @Test
    void refusesUnauthorizedReviewBeforeLookingUpTheApplication() {
        assertThatThrownBy(() -> service().review(ADMIN_ID, new ReviewCommand(PUBLIC_ID, true, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
        verifyNoInteractions(applications, users, qualifications, logs);
    }

    @Test
    void doesNotWriteSideEffectsWhenPendingUpdateLosesTheRace() {
        var current = CreatorApplication.restore(3L, PUBLIC_ID, USER_ID, CreatorApplicationCategory.CAFE,
                "about the creator", "plan", null, CreatorApplicationStatus.PENDING, NOW.minusDays(1),
                null, null, null, null);
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        given(applications.findUserIdByPublicId(PUBLIC_ID)).willReturn(Optional.of(USER_ID));
        given(users.isActiveForUpdate(USER_ID)).willReturn(true);
        given(admins.lockCreatorReviewAccess(ADMIN_ID)).willReturn(true);
        given(payoutAccounts.existsByUserId(USER_ID)).willReturn(true);
        given(applications.findByPublicId(PUBLIC_ID)).willReturn(Optional.of(current));
        given(applications.findById(3L)).willReturn(Optional.of(current.reject(ADMIN_ID, NOW, "사유")));

        assertThatThrownBy(() -> service().review(ADMIN_ID, new ReviewCommand(PUBLIC_ID, true, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CreatorErrorCode.ALREADY_REVIEWED));
        verify(applications).updatePendingReview(any());
        verify(qualifications, never()).insert(any());
        verify(qualifications, never()).appendHistory(any());
        verifyNoInteractions(logs);
    }

    @Test
    void rejectsNullApplicationIdAndUnexpectedApprovalReason() {
        given(admins.canReviewCreatorApplications(ADMIN_ID)).willReturn(true);
        assertThatThrownBy(() -> service().review(ADMIN_ID, new ReviewCommand(null, true, null)))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        assertThatThrownBy(() -> service().review(ADMIN_ID, new ReviewCommand(PUBLIC_ID, true, "사유")))
                .isInstanceOfSatisfying(BusinessException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.INVALID_INPUT));
        verifyNoInteractions(applications, users, qualifications, logs);
    }
}
