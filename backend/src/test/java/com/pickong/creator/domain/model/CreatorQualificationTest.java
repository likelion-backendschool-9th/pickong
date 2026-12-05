package com.pickong.creator.domain.model;

import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_APPROVAL_SOURCE;
import static com.pickong.creator.domain.vo.CreatorApplicationCategory.CAFE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.creator.domain.CreatorDomainException;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import com.pickong.creator.domain.vo.CreatorStatus;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class CreatorQualificationTest {

    private static final OffsetDateTime SUBMITTED = OffsetDateTime.parse("2026-12-01T10:00:00+09:00");
    private static final OffsetDateTime REVIEWED = SUBMITTED.plusHours(1);
    private static final UUID PUBLIC_ID = UUID.fromString("c401eb92-7621-451a-b8d8-3e7b602b159a");

    @Test
    void grantsAnUngradedQualificationFromTheStoredApprovedApplicationAndDerivesItsMember() {
        var approved = pending().approve(23L, REVIEWED);
        var creator = Creator.fromApprovedApplication(approved);

        assertThat(creator.getId()).isNull();
        assertThat(creator.getUserId()).isEqualTo(approved.getUserId());
        assertThat(creator.getApprovedApplicationId()).isEqualTo(approved.getId());
        assertThat(creator.getStatus()).isEqualTo(CreatorStatus.APPROVED);
        assertThat(creator.getGradeId()).isNull();
        assertThat(creator.getApprovedAt()).isEqualTo(REVIEWED);
        assertThat(creator.getCreatedAt()).isEqualTo(REVIEWED);
        assertThat(creator.getUpdatedAt()).isEqualTo(REVIEWED);
        assertThat(creator.getSuspendedAt()).isNull();
    }

    @Test
    void assignsAGradeWithoutChangingApproval() {
        var stored = storedCreator(7L, 9L, REVIEWED);
        var assigned = stored.assignGrade(4L, REVIEWED.plusDays(1));

        assertThat(assigned.getGradeId()).isEqualTo(4L);
        assertThat(assigned.getStatus()).isEqualTo(CreatorStatus.APPROVED);
        assertThat(assigned.getApprovedAt()).isEqualTo(REVIEWED);
        assertThat(assigned.getUpdatedAt()).isEqualTo(REVIEWED.plusDays(1));
    }

    @Test
    void rejectsGradeAssignmentForSuspendedOrUnsavedQualification() {
        var suspended = Creator.restore(31L, 7L, 9L, null, CreatorStatus.SUSPENDED,
                REVIEWED, REVIEWED, REVIEWED, REVIEWED);
        assertThatThrownBy(() -> suspended.assignGrade(4L, REVIEWED.plusDays(1)))
                .isInstanceOf(CreatorDomainException.class);
        assertThatThrownBy(() -> Creator.fromApprovedApplication(pending().approve(23L, REVIEWED))
                .assignGrade(4L, REVIEWED))
                .isInstanceOf(CreatorDomainException.class);
    }

    @Test
    void doesNotGrantQualificationFromPendingRejectedUnsavedOrRedactedApplications() {
        var pending = pending();
        var rejected = pending.reject(23L, REVIEWED, "보완 필요");
        var unsaved = CreatorApplication.submit(7L, "CAFE", "지역 여행을 기록합니다", "동네 지도", null, SUBMITTED)
                .approve(23L, REVIEWED);
        var redacted = CreatorApplication.restore(9L, PUBLIC_ID, 7L, null, null, null, null,
                CreatorApplicationStatus.APPROVED, SUBMITTED, 23L, REVIEWED, null, REVIEWED.plusDays(1));

        for (var invalid : new CreatorApplication[]{null, pending, rejected, unsaved, redacted}) {
            rejectsSource(() -> Creator.fromApprovedApplication(invalid));
        }
    }

    @Test
    void restoresAnExistingSuspendedQualificationWithoutPerformingATransition() {
        var suspendedAt = REVIEWED.plusDays(2);
        var creator = Creator.restore(31L, 7L, 9L, 2L, CreatorStatus.SUSPENDED,
                REVIEWED, suspendedAt, REVIEWED, suspendedAt);

        assertThat(creator.getStatus()).isEqualTo(CreatorStatus.SUSPENDED);
        assertThat(creator.getSuspendedAt()).isEqualTo(suspendedAt);
        assertThat(creator.getGradeId()).isEqualTo(2L);
    }

    @Test
    void initialHistoryTakesItsQualificationIdAndTheApprovalActorApplicationAndTime() {
        var approved = pending().approve(23L, REVIEWED);
        var stored = storedCreator(7L, 9L, REVIEWED.withOffsetSameInstant(ZoneOffset.UTC));
        var history = CreatorStatusHistory.initialApproval(stored, approved);

        assertThat(history.getId()).isNull();
        assertThat(history.getCreatorId()).isEqualTo(31L);
        assertThat(history.getStatus()).isEqualTo(CreatorStatus.APPROVED);
        assertThat(history.getChangedBy()).isEqualTo(23L);
        assertThat(history.getApplicationId()).isEqualTo(9L);
        assertThat(history.getChangedAt()).isEqualTo(REVIEWED);
        assertThat(history.getReason()).isNull();
    }

    @Test
    void initialHistoryRejectsUnsavedQualificationOrAnotherMemberApplicationOrApprovalTime() {
        var approved = pending().approve(23L, REVIEWED);
        rejectsSource(() -> CreatorStatusHistory.initialApproval(Creator.fromApprovedApplication(approved), approved));
        rejectsSource(() -> CreatorStatusHistory.initialApproval(storedCreator(8L, 9L, REVIEWED), approved));
        rejectsSource(() -> CreatorStatusHistory.initialApproval(storedCreator(7L, 10L, REVIEWED), approved));
        rejectsSource(() -> CreatorStatusHistory.initialApproval(storedCreator(7L, 9L, REVIEWED.plusSeconds(1)), approved));
        rejectsSource(() -> CreatorStatusHistory.initialApproval(storedCreator(7L, 9L, REVIEWED),
                pending().reject(23L, REVIEWED, "보완 필요")));
    }

    @Test
    void restoresHistoryWithAnOptionalApplicationReference() {
        var history = CreatorStatusHistory.restore(45L, 31L, CreatorStatus.SUSPENDED, 23L,
                null, REVIEWED.plusDays(2), "기존 기록");

        assertThat(history.getId()).isEqualTo(45L);
        assertThat(history.getApplicationId()).isNull();
        assertThat(history.getReason()).isEqualTo("기존 기록");
        assertThat(history.getStatus()).isEqualTo(CreatorStatus.SUSPENDED);
    }

    private static Creator storedCreator(long user, long application, OffsetDateTime approvedAt) {
        return Creator.restore(31L, user, application, null, CreatorStatus.APPROVED,
                approvedAt, null, approvedAt, approvedAt);
    }

    private static CreatorApplication pending() {
        return CreatorApplication.restore(9L, PUBLIC_ID, 7L, CAFE, "지역 여행을 기록합니다", "동네 지도", null,
                CreatorApplicationStatus.PENDING, SUBMITTED, null, null, null, null);
    }

    private static void rejectsSource(ThrowingCallable operation) {
        assertThatThrownBy(operation).isInstanceOfSatisfying(CreatorDomainException.class,
                error -> assertThat(error.getReason()).isEqualTo(INVALID_APPROVAL_SOURCE));
    }
}
