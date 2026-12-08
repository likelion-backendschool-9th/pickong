package com.pickong.creator.application.service;

import static com.pickong.creator.domain.CreatorErrorCode.*;
import static com.pickong.creator.application.port.in.CreatorReviewUseCase.ApplicationList.PENDING;
import static com.pickong.creator.application.port.in.CreatorReviewUseCase.ApplicationList.REVIEWED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.error.ErrorCode;
import com.pickong.creator.adapter.out.persistence.entity.CreatorGradeJpaEntity;
import com.pickong.creator.adapter.out.persistence.repository.CreatorGradeJpaRepository;
import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.application.port.in.CreatorReviewUseCase;
import com.pickong.creator.application.port.in.CreatorReviewUseCase.ReviewCommand;
import com.pickong.creator.application.port.in.CreatorUseCase;
import com.pickong.creator.application.port.in.CreatorUseCase.ApplyCommand;
import com.pickong.creator.application.port.in.PayoutAccountUseCase;
import com.pickong.creator.application.port.in.PayoutAccountUseCase.SaveCommand;
import com.pickong.creator.application.port.out.CreatorApplicationPersistencePort;
import com.pickong.creator.application.port.out.CreatorQualificationPersistencePort;
import com.pickong.creator.domain.model.CreatorApplication;
import com.pickong.creator.domain.model.CreatorGrade;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import com.pickong.creator.domain.vo.CreatorStatus;
import com.pickong.moderation.application.dto.SanctionCommand;
import com.pickong.moderation.application.port.in.SanctionUseCase;
import com.pickong.moderation.domain.vo.SanctionType;
import com.pickong.user.application.port.in.UserWithdrawalUseCase;
import com.pickong.user.domain.UserErrorCode;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class CreatorApplicationIntegrationTest {

    private static final ApplyCommand FORM = new ApplyCommand("FOOD", "공개 채널에서 지역 맛집을 소개합니다.",
            "동네별 컬렉션을 만들겠습니다.", "https://example.com/channel");
    private static final String REASON = "추가 설명이 필요합니다.";
    private static final String TARGET = "CREATOR_APPLICATION";

    @Autowired CreatorUseCase member;
    @Autowired CreatorReviewUseCase admin;
    @Autowired CreatorApplicationPersistencePort applications;
    @Autowired CreatorQualificationPersistencePort qualifications;
    @Autowired CreatorGradeJpaRepository grades;
    @Autowired UserWithdrawalUseCase withdrawals;
    @Autowired SanctionUseCase sanctions;
    @Autowired ApplicationEventPublisher events;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired Clock clock;
    @Autowired PayoutAccountUseCase payoutAccounts;

    private final List<Long> users = new ArrayList<>();
    private final List<Long> admins = new ArrayList<>();
    private final List<Long> gradeIds = new ArrayList<>();
    private long userId;
    private long otherUserId;
    private long adminId;
    private long secondAdminId;

    @BeforeEach
    void setUp() {
        userId = insertUser();
        otherUserId = insertUser();
        adminId = insertAdmin("OPERATOR", "ACTIVE");
        secondAdminId = insertAdmin("SUPER_ADMIN", "ACTIVE");
        registerAccount(userId);
        registerAccount(otherUserId);
    }

    @AfterEach
    void removeFixtures() {
        for (long user : users) {
            jdbc.update("""
                    DELETE FROM creator_status_histories WHERE creator_id IN (SELECT id FROM creators WHERE user_id = ?)
                    """, user);
            jdbc.update("DELETE FROM creators WHERE user_id = ?", user);
            jdbc.update("DELETE FROM creator_applications WHERE user_id = ?", user);
            jdbc.update("DELETE FROM payout_accounts WHERE user_id = ?", user);
            jdbc.update("DELETE FROM user_sanctions WHERE user_id = ?", user);
            jdbc.update("DELETE FROM users WHERE id = ?", user);
        }
        for (long admin : admins) {
            jdbc.update("DELETE FROM admin_action_logs WHERE admin_id = ?", admin);
            jdbc.update("DELETE FROM admins WHERE id = ?", admin);
        }
        for (long id : gradeIds) {
            jdbc.update("DELETE FROM creator_grades WHERE id = ?", id);
        }
    }

    @Test
    void roundTripsTheDomainUuidGeneratedIdAndApplicationContents() {
        CreatorApplication draft = draft(userId);
        CreatorApplication saved = transaction(() -> applications.insert(draft));
        assertThat(saved.getId()).isPositive();
        assertThat(saved.getPublicId()).isEqualTo(draft.getPublicId());
        assertThat(applications.findByPublicId(draft.getPublicId())).get()
                .usingRecursiveComparison().isEqualTo(saved);
        assertThat(applications.findLatest(userId)).get()
                .usingRecursiveComparison().isEqualTo(saved);
        assertThat(saved.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
        assertThat(saved.getSubmittedAt()).isEqualTo(draft.getSubmittedAt());
        assertThat(saved.getIntro()).isEqualTo(FORM.intro());
        assertThat(saved.getPlan()).isEqualTo(FORM.plan());
        assertThat(saved.getChannelUrl()).isEqualTo(FORM.channelUrl());
        assertThat(saved.getRejectionReason()).isNull();
    }

    @Test
    void duplicatePendingUsesThePartialIndexAndDoesNotMislabelOtherConstraints() {
        member.apply(userId, FORM);
        assertError(ALREADY_PENDING, () -> transaction(() -> applications.insert(draft(userId))));
        assertThatThrownBy(() -> transaction(() -> applications.insert(draft(Long.MAX_VALUE))))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("fk_creator_applications_user");
        assertThat(applications.findHistory(userId)).hasSize(1);
    }

    @Test
    void memberSeesOnlyOwnHistoryAndCanReapplyAfterRejection() {
        assertThat(member.myStatus(userId).status()).isEqualTo("NONE");
        assertThat(member.myStatus(userId).application()).isNull();
        assertThat(member.myStatus(userId).feeRate()).isNull();
        var other = member.apply(otherUserId, FORM);
        var first = member.apply(userId, FORM);
        assertError(ALREADY_PENDING, () -> member.apply(userId, FORM));
        var decided = admin.review(adminId, decision(first.publicId(), false));
        var latest = member.apply(userId, FORM);
        assertThat(latest.publicId()).isNotEqualTo(first.publicId());
        assertThat(latest.status()).isEqualTo(CreatorApplicationStatus.PENDING);
        assertThat(latest.reviewedAt()).isNull();
        assertThat(latest.rejectReason()).isNull();
        var result = member.myStatus(userId);
        assertThat(result.status()).isEqualTo("PENDING");
        assertThat(result.qualificationStatus()).isNull();
        assertThat(result.feeRate()).isNull();
        assertThat(result.application()).isEqualTo(latest);
        assertThat(result.history()).containsExactly(latest, decided).doesNotContain(other);
        assertError(ALREADY_REVIEWED, () -> admin.review(adminId, decision(first.publicId(), true)));
        assertThat(applications.findLatest(userId)).get()
                .extracting(CreatorApplication::getPublicId).isEqualTo(latest.publicId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUSPENDED", "BANNED", "WITHDRAWN_PENDING", "WITHDRAWN"})
    void blocksIneligibleMemberStates(String status) {
        setStatus(userId, status);
        assertError(CREATOR_APPLICATION_NOT_ALLOWED, () -> member.apply(userId, FORM));
    }

    @Test
    void blocksMissingMemberAndApplication() {
        assertError(UserErrorCode.USER_NOT_FOUND, () -> member.apply(Long.MAX_VALUE, FORM));
        assertError(CREATOR_APPLICATION_NOT_FOUND, () -> admin.review(adminId, decision(UUID.randomUUID(), true)));
    }

    @Test
    void approvalCreatesQualificationAndHistoryAndReusesTheAdminLog() {
        var pending = member.apply(userId, FORM);
        var reviewed = admin.review(adminId, decision(pending.publicId(), true));
        assertThat(reviewed.status()).isEqualTo(CreatorApplicationStatus.APPROVED);
        assertThat(reviewed.rejectReason()).isNull();
        var source = applications.findByPublicId(pending.publicId()).orElseThrow();
        assertThat(source.getReviewerAdminId()).isEqualTo(adminId);
        assertThat(source.getReviewedAt()).isEqualTo(reviewed.reviewedAt());
        var creator = qualifications.findByUserId(userId).orElseThrow();
        var grade = qualifications.findGrade(creator.getGradeId()).orElseThrow();
        assertThat(grade.getName()).isEqualTo(CreatorGrade.DEFAULT_NAME);
        assertThat(grade.getFeeRate()).isEqualByComparingTo("0.30");
        var overview = member.myStatus(userId);
        assertThat(overview.feeRate()).isEqualByComparingTo("0.30");
        assertThat(overview.account().accountNumberMasked()).isEqualTo("********6789");
        assertThat(overview.account().accountNumberMasked()).doesNotContain("110123456789");
        assertThat(creator.getStatus()).isEqualTo(CreatorStatus.APPROVED);
        assertThat(creator.getApprovedApplicationId()).isEqualTo(source.getId());
        assertThat(creator.getApprovedAt()).isEqualTo(source.getReviewedAt());
        assertThat(qualifications.findById(creator.getId())).get()
                .usingRecursiveComparison().isEqualTo(creator);
        assertThat(qualifications.findByApprovedApplicationId(source.getId())).get()
                .usingRecursiveComparison().isEqualTo(creator);
        assertThat(qualifications.findHistory(creator.getId())).singleElement().satisfies(history -> {
            assertThat(history.getStatus()).isEqualTo(CreatorStatus.APPROVED);
            assertThat(history.getChangedBy()).isEqualTo(adminId);
            assertThat(history.getChangedAt()).isEqualTo(source.getReviewedAt());
            assertThat(history.getApplicationId()).isEqualTo(source.getId());
        });
        assertLog(source.getId(), "APPROVE_CREATOR_APPLICATION");
        assertError(ALREADY_CREATOR, () -> member.apply(userId, FORM));
        assertError(ALREADY_REVIEWED, () -> admin.review(adminId, decision(pending.publicId(), true)));
        assertThat(member.myStatus(userId).qualificationStatus()).isEqualTo(CreatorStatus.APPROVED);
        assertThat(member.myStatus(userId).status()).isEqualTo("APPROVED");
        jdbc.update("UPDATE creators SET grade_id = NULL WHERE user_id = ?", userId);
        assertThat(member.myStatus(userId).feeRate()).isNull();
        assertThat(qualifications.findByUserId(userId).orElseThrow().getGradeId()).isNull();
    }

    @Test
    void applyAndApprovalRequireAPayoutAccount() {
        long bare = insertUser();
        assertError(PAYOUT_ACCOUNT_REQUIRED, () -> member.apply(bare, FORM));
        assertThat(applications.findLatest(bare)).isEmpty();

        var pending = member.apply(userId, FORM);
        jdbc.update("DELETE FROM payout_accounts WHERE user_id = ?", userId);
        assertError(PAYOUT_ACCOUNT_REQUIRED, () -> admin.review(adminId, decision(pending.publicId(), true)));
        assertThat(applications.findByPublicId(pending.publicId()).orElseThrow().getStatus())
                .isEqualTo(CreatorApplicationStatus.PENDING);
        assertThat(qualifications.findByUserId(userId)).isEmpty();
        registerAccount(userId);
        admin.review(adminId, decision(pending.publicId(), false));
        registerAccount(userId);
        member.apply(userId, FORM);
    }

    @Test
    void missingDefaultGradeRollsBackApproval() {
        var pending = member.apply(userId, FORM);
        jdbc.update("DELETE FROM creator_grades WHERE name = '일반'");
        try {
            assertError(DEFAULT_CREATOR_GRADE_NOT_FOUND, () -> admin.review(adminId, decision(pending.publicId(), true)));
            assertThat(applications.findByPublicId(pending.publicId()).orElseThrow().getStatus())
                    .isEqualTo(CreatorApplicationStatus.PENDING);
            assertThat(qualifications.findByUserId(userId)).isEmpty();
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM admin_action_logs WHERE target_type = 'CREATOR_APPLICATION' AND target_id = ?
                    """, Long.class, applications.findByPublicId(pending.publicId()).orElseThrow().getId())).isZero();
        } finally {
            jdbc.update("""
                    INSERT INTO creator_grades (name, fee_rate)
                    SELECT '일반', 0.30 WHERE NOT EXISTS (SELECT 1 FROM creator_grades WHERE name = '일반')
                    """);
        }
    }

    @Test
    void creatorOverviewDoesNotHideACipherFailureAsAMissingAccount() {
        jdbc.update("UPDATE payout_accounts SET account_number_ciphertext = ? WHERE user_id = ?", new byte[] {1, 2, 3}, userId);
        assertError(PAYOUT_ACCOUNT_UNAVAILABLE, () -> member.myStatus(userId));
    }

    @Test
    void rejectionPersistsNormalizedReasonButDoesNotDuplicateItOrCreateAQualification() {
        var pending = member.apply(userId, FORM);
        var rejected = admin.review(adminId, decision(pending.publicId(), false));
        var persisted = applications.findByPublicId(pending.publicId()).orElseThrow();
        assertThat(rejected.status()).isEqualTo(CreatorApplicationStatus.REJECTED);
        assertThat(persisted.getRejectionReason()).isEqualTo(REASON);
        assertThat(persisted.getReviewerAdminId()).isEqualTo(adminId);
        assertThat(persisted.getReviewedAt()).isEqualTo(rejected.reviewedAt());
        assertThat(qualifications.findByUserId(userId)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM creator_status_histories WHERE application_id = ?",
                Long.class, persisted.getId())).isZero();
        assertLog(persisted.getId(), "REJECT_CREATOR_APPLICATION");
        assertError(ALREADY_REVIEWED, () -> admin.review(adminId, decision(pending.publicId(), false)));
    }

    @Test
    void restoresSuspendedQualificationAndGradeWithoutRounding() {
        var pending = member.apply(userId, FORM);
        admin.review(adminId, decision(pending.publicId(), true));
        var grade = grades.saveAndFlush(CreatorGradeJpaEntity.from(
                CreatorGrade.create("test-" + UUID.randomUUID(), new BigDecimal("0.30"), now()))).toDomain();
        gradeIds.add(grade.getId());
        jdbc.update("UPDATE creators SET status = 'SUSPENDED', suspended_at = now(), grade_id = ? WHERE user_id = ?",
                grade.getId(), userId);
        assertThat(qualifications.findByUserId(userId)).get().satisfies(saved -> {
            assertThat(saved.getStatus()).isEqualTo(CreatorStatus.SUSPENDED);
            assertThat(saved.getSuspendedAt()).isNotNull();
            assertThat(saved.getGradeId()).isEqualTo(grade.getId());
        });
        assertThat(qualifications.findGrade(grade.getId())).get().extracting(CreatorGrade::getFeeRate)
                .isEqualTo(new BigDecimal("0.30"));
        assertThat(member.myStatus(userId).status()).isEqualTo("SUSPENDED");
        assertThat(member.myStatus(userId).application().status()).isEqualTo(CreatorApplicationStatus.APPROVED);
        assertThat(member.myStatus(userId).feeRate()).isEqualByComparingTo("0.30");
        assertError(ALREADY_CREATOR, () -> member.apply(userId, FORM));
    }

    @Test
    void mapsAdminListsAndCountWithTheSameVisibilityAndTieBreaker() {
        var earlier = member.apply(userId, FORM);
        admin.review(adminId, decision(earlier.publicId(), false));
        var active = member.apply(userId, FORM);
        var suspended = member.apply(otherUserId, FORM);
        setStatus(otherUserId, "SUSPENDED");
        long pendingWithdrawal = insertUser();
        long completedWithdrawal = insertUser();
        long redacted = insertUser();
        registerAccount(pendingWithdrawal);
        registerAccount(completedWithdrawal);
        registerAccount(redacted);
        var withdrawingApplication = member.apply(pendingWithdrawal, FORM);
        var withdrawnApplication = member.apply(completedWithdrawal, FORM);
        var redactedApplication = member.apply(redacted, FORM);
        setStatus(pendingWithdrawal, "WITHDRAWN_PENDING");
        setStatus(completedWithdrawal, "WITHDRAWN");
        transaction(() -> {
            applications.redactByUserId(redacted, now());
            return null;
        });
        jdbc.update("UPDATE creator_applications SET submitted_at = ? WHERE public_id IN (?, ?)",
                now().minusHours(1), active.publicId(), suspended.publicId());

        long cs = insertAdmin("STAFF", "ACTIVE");
        List<AdminCreatorApplicationView> pending = admin.applications(cs, PENDING);
        assertThat(pending).extracting(item -> item.application().publicId())
                .containsExactly(suspended.publicId(), active.publicId())
                .doesNotContain(withdrawingApplication.publicId(), withdrawnApplication.publicId(),
                        redactedApplication.publicId());
        assertThat(pending).extracting(AdminCreatorApplicationView::reviewable).containsExactly(false, true);
        assertThat(pending).allSatisfy(view -> {
            assertThat(view.userPublicId()).isNotNull();
            assertThat(view.username()).startsWith("creator");
            assertThat(view.displayName()).isEqualTo("Creator Fixture");
            assertThat(view.profileImageUrl()).isEqualTo("https://example.com/profile");
        });
        assertThat(admin.pendingCount(cs)).isEqualTo(pending.size());
        assertThat(admin.applications(cs, REVIEWED)).singleElement().satisfies(item -> {
            assertThat(item.application().publicId()).isEqualTo(earlier.publicId());
            assertThat(item.reviewable()).isFalse();
        });
        assertError(CREATOR_APPLICATION_NOT_REVIEWABLE,
                () -> admin.review(adminId, decision(suspended.publicId(), true)));
    }

    @Test
    void reviewedListContainsBothDecisions() {
        var rejected = member.apply(userId, FORM);
        var approved = member.apply(otherUserId, FORM);
        admin.review(adminId, decision(rejected.publicId(), false));
        admin.review(adminId, decision(approved.publicId(), true));
        assertThat(admin.applications(adminId, REVIEWED)).extracting(item -> item.application().publicId())
                .containsExactly(approved.publicId(), rejected.publicId());
        assertThat(admin.pendingCount(adminId)).isZero();
    }

    @Test
    void preventsCsAndDisabledAdminsFromReviewingAndDisabledAdminsFromReading() {
        var pending = member.apply(userId, FORM);
        var command = decision(pending.publicId(), true);
        long cs = insertAdmin("STAFF", "ACTIVE");
        long disabled = insertAdmin("SUPER_ADMIN", "DISABLED");
        assertError(CommonErrorCode.FORBIDDEN, () -> admin.review(cs, command));
        assertError(CommonErrorCode.FORBIDDEN, () -> admin.review(disabled, command));
        assertError(CommonErrorCode.FORBIDDEN, () -> admin.applications(disabled, PENDING));
        assertError(CommonErrorCode.FORBIDDEN, () -> admin.pendingCount(disabled));
        assertThat(admin.applications(cs, PENDING)).hasSize(1);
    }

    @Test
    void bulkReviewDoesNotReturnThePreviouslyReadJpaState() {
        var pending = member.apply(userId, FORM);
        transaction(() -> {
            var previous = applications.findByPublicId(pending.publicId()).orElseThrow();
            assertThat(applications.updatePendingReview(previous.reject(adminId, now(), REASON))).isTrue();
            assertThat(applications.updatePendingReview(previous.approve(adminId, now()))).isFalse();
            assertThat(applications.findById(previous.getId())).get()
                    .extracting(CreatorApplication::getStatus).isEqualTo(CreatorApplicationStatus.REJECTED);
            return null;
        });
    }

    @Test
    void completedWithdrawalRedactsAllRoundsAndKeepsDecisionsAndReferences() {
        var rejected = member.apply(userId, FORM);
        admin.review(adminId, decision(rejected.publicId(), false));
        var approved = member.apply(userId, FORM);
        admin.review(adminId, decision(approved.publicId(), true));
        var other = member.apply(otherUserId, FORM);
        var before = applications.findHistory(userId);
        var creator = qualifications.findByUserId(userId).orElseThrow();

        requestWithdrawal(userId);
        assertThat(applications.findHistory(userId)).allSatisfy(app -> assertThat(app.isRedacted()).isFalse());
        ageWithdrawal(userId);
        assertThat(withdrawals.anonymize(userId)).isTrue();

        var after = applications.findHistory(userId);
        assertThat(after).hasSameSizeAs(before);
        for (int index = 0; index < before.size(); index++) {
            var redacted = after.get(index);
            assertThat(redacted.isRedacted()).isTrue();
            assertThat(redacted).usingRecursiveComparison()
                    .ignoringFields("category", "intro", "plan", "channelUrl", "rejectionReason", "redactedAt")
                    .isEqualTo(before.get(index));
            assertThat(redacted.getCategory()).isNull();
            assertThat(redacted.getIntro()).isNull();
            assertThat(redacted.getPlan()).isNull();
            assertThat(redacted.getChannelUrl()).isNull();
            assertThat(redacted.getRejectionReason()).isNull();
        }
        assertThat(qualifications.findHistory(creator.getId())).singleElement().satisfies(history ->
                assertThat(history.getApplicationId()).isEqualTo(creator.getApprovedApplicationId()));
        assertThat(qualifications.findByUserId(userId)).get().extracting(value -> value.getStatus())
                .isEqualTo(CreatorStatus.APPROVED);
        assertThat(applications.findByPublicId(other.publicId())).get()
                .extracting(CreatorApplication::getIntro).isEqualTo(FORM.intro());
        transaction(() -> {
            events.publishEvent(new UserWithdrawnEvent(userId));
            return null;
        });
        assertThat(applications.findHistory(userId)).usingRecursiveFieldByFieldElementComparator().containsExactlyElementsOf(after);
        assertThat(admin.applications(adminId, REVIEWED)).isEmpty();
        assertThat(admin.pendingCount(adminId)).isEqualTo(1);
        assertError(CREATOR_APPLICATION_NOT_ALLOWED, () -> member.apply(userId, FORM));
        assertError(CREATOR_APPLICATION_NOT_REVIEWABLE, () -> admin.review(adminId, decision(rejected.publicId(), true)));
    }

    @Test
    void completedWithdrawalDoesNotTurnPendingIntoAReview() {
        var pending = member.apply(userId, FORM);
        requestWithdrawal(userId);
        assertThat(admin.pendingCount(adminId)).isZero();
        assertError(CREATOR_APPLICATION_NOT_ALLOWED, () -> member.apply(userId, FORM));
        assertError(CREATOR_APPLICATION_NOT_REVIEWABLE, () -> admin.review(adminId, decision(pending.publicId(), true)));
        ageWithdrawal(userId);
        assertThat(withdrawals.anonymize(userId)).isTrue();
        var redacted = applications.findByPublicId(pending.publicId()).orElseThrow();
        assertThat(redacted.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
        assertThat(redacted.isRedacted()).isTrue();
        assertThat(redacted.getReviewerAdminId()).isNull();
        assertThat(admin.applications(adminId, PENDING)).isEmpty();
        assertThat(admin.pendingCount(adminId)).isZero();
        assertError(CREATOR_APPLICATION_NOT_REVIEWABLE, () -> admin.review(adminId, decision(pending.publicId(), false)));
    }

    @Test
    void failedRedactionRollsBackAnonymizationAndCanBeRetried() {
        var pending = member.apply(userId, FORM);
        requestWithdrawal(userId);
        ageWithdrawal(userId);
        String constraint = "ck_creator_test_fail_redaction";
        jdbc.execute("ALTER TABLE creator_applications ADD CONSTRAINT " + constraint
                + " CHECK (user_id <> " + userId + " OR redacted_at IS NULL) NOT VALID");
        try {
            assertThatThrownBy(() -> withdrawals.anonymize(userId)).hasStackTraceContaining(constraint);
            assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id = ?", String.class, userId))
                    .isEqualTo("WITHDRAWN_PENDING");
            assertThat(applications.findByPublicId(pending.publicId())).get()
                    .extracting(CreatorApplication::getIntro).isEqualTo(FORM.intro());
        } finally {
            dropConstraint("creator_applications", constraint);
        }
        assertThat(withdrawals.anonymize(userId)).isTrue();
    }

    @ParameterizedTest
    @CsvSource({"true,true", "false,false", "true,false", "false,true"})
    void exactlyOneConcurrentReviewWins(boolean approveFirst, boolean approveSecond) throws Exception {
        var pending = member.apply(userId, FORM);
        var outcome = race(() -> admin.review(adminId, decision(pending.publicId(), approveFirst)),
                () -> admin.review(secondAdminId, decision(pending.publicId(), approveSecond)));
        assertLoser(outcome, ALREADY_REVIEWED);
        var current = applications.findByPublicId(pending.publicId()).orElseThrow();
        assertThat(current.getReviewerAdminId()).isEqualTo(adminId);
        assertThat(current.getStatus()).isEqualTo(
                approveFirst ? CreatorApplicationStatus.APPROVED : CreatorApplicationStatus.REJECTED);
        assertThat(qualifications.existsByUserId(userId)).isEqualTo(approveFirst);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM creator_status_histories WHERE application_id = ?",
                Long.class, current.getId())).isEqualTo(approveFirst ? 1L : 0L);
        assertLog(current.getId(), approveFirst ? "APPROVE_CREATOR_APPLICATION" : "REJECT_CREATOR_APPLICATION");
    }

    @Test
    void concurrentMemberApplicationsLeaveOnePendingRound() throws Exception {
        var outcome = race(() -> member.apply(userId, FORM), () -> member.apply(userId, FORM));
        assertLoser(outcome, ALREADY_PENDING);
        assertThat(applications.findHistory(userId)).hasSize(1);
    }

    @Test
    void concurrentApprovalPreventsNewApplicationAfterQualificationCommits() throws Exception {
        var pending = member.apply(userId, FORM);
        var outcome = race(() -> admin.review(adminId, decision(pending.publicId(), true)),
                () -> member.apply(userId, FORM));
        assertLoser(outcome, ALREADY_CREATOR);
        assertThat(applications.findHistory(userId)).hasSize(1);
    }

    @Test
    void sanctionWinningTheMemberLockPreventsReview() throws Exception {
        var pending = member.apply(userId, FORM);
        var outcome = race(() -> sanctions.sanction(new SanctionCommand(userId, SanctionType.SUSPEND, "test",
                        Duration.ofHours(168), adminId, null)),
                () -> admin.review(adminId, decision(pending.publicId(), true)));
        assertLoser(outcome, CREATOR_APPLICATION_NOT_REVIEWABLE);
        assertUnchanged(pending.publicId());
    }

    @Test
    void withdrawalWinningTheMemberLockPreventsReview() throws Exception {
        var pending = member.apply(userId, FORM);
        var outcome = race(() -> { requestWithdrawal(userId); return null; },
                () -> admin.review(adminId, decision(pending.publicId(), true)));
        assertLoser(outcome, CREATOR_APPLICATION_NOT_REVIEWABLE);
        assertUnchanged(pending.publicId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"status = 'DISABLED'", "role = 'STAFF'"})
    void adminStateChangeWinningTheShareLockPreventsReview(String assignment) throws Exception {
        var pending = member.apply(userId, FORM);
        var outcome = race(() -> jdbc.update("UPDATE admins SET " + assignment + " WHERE id = ?", adminId),
                () -> admin.review(adminId, decision(pending.publicId(), true)));
        assertLoser(outcome, CommonErrorCode.FORBIDDEN);
        assertUnchanged(pending.publicId());
    }

    @Test
    void disableWaitsForAnInFlightAuthorizedReview() throws Exception {
        var pending = member.apply(userId, FORM);
        var outcome = race(() -> admin.review(adminId, decision(pending.publicId(), true)),
                () -> jdbc.update("UPDATE admins SET status = 'DISABLED' WHERE id = ?", adminId));
        assertThat(outcome).isNull();
        var saved = applications.findByPublicId(pending.publicId()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(CreatorApplicationStatus.APPROVED);
        assertLog(saved.getId(), "APPROVE_CREATOR_APPLICATION");
        assertError(CommonErrorCode.FORBIDDEN, () -> admin.pendingCount(adminId));
    }

    @ParameterizedTest
    @ValueSource(strings = {"creators", "creator_status_histories", "admin_action_logs"})
    void actualDbWriteFailureRollsBackReviewAndEverySideEffect(String table) {
        var pending = member.apply(userId, FORM);
        long applicationId = applications.findByPublicId(pending.publicId()).orElseThrow().getId();
        String constraint = "ck_creator_test_fail_review";
        String rule = switch (table) {
            case "creators" -> "user_id <> " + userId;
            case "creator_status_histories" -> "application_id <> " + applicationId;
            case "admin_action_logs" -> "target_type <> 'CREATOR_APPLICATION' OR target_id <> " + applicationId;
            default -> throw new IllegalArgumentException(table);
        };
        jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT " + constraint + " CHECK (" + rule + ") NOT VALID");
        try {
            assertThatThrownBy(() -> admin.review(adminId, decision(pending.publicId(), true)))
                    .hasStackTraceContaining(constraint);
            if ("admin_action_logs".equals(table)) {
                assertThatThrownBy(() -> admin.review(adminId, decision(pending.publicId(), false)))
                        .hasStackTraceContaining(constraint);
            }
        } finally {
            dropConstraint(table, constraint);
        }
        assertUnchanged(pending.publicId());
        assertThat(jdbc.queryForObject("SELECT count(*) FROM creator_status_histories WHERE application_id = ?",
                Long.class, applicationId)).isZero();
    }

    private void assertUnchanged(UUID publicId) {
        var snapshot = applications.findByPublicId(publicId).orElseThrow();
        assertThat(snapshot.getStatus()).isEqualTo(CreatorApplicationStatus.PENDING);
        assertThat(snapshot.getReviewerAdminId()).isNull();
        assertThat(qualifications.findByUserId(userId)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM admin_action_logs WHERE target_type = ? AND target_id = ?",
                Long.class, TARGET, snapshot.getId())).isZero();
    }

    private void assertLog(long applicationId, String action) {
        assertThat(jdbc.queryForList("""
                SELECT admin_id, action_type, reason, detail, source_report_id FROM admin_action_logs
                 WHERE target_type = ? AND target_id = ?
                """, TARGET, applicationId)).singleElement().satisfies(log -> {
                    assertThat(log.get("admin_id")).isEqualTo(adminId);
                    assertThat(log.get("action_type")).isEqualTo(action);
                    assertThat(log.get("reason")).isNull();
                    assertThat(log.get("detail")).isNull();
                    assertThat(log.get("source_report_id")).isNull();
                });
    }

    private Throwable race(Supplier<?> first, Callable<?> second) throws Exception {
        var locked = new CompletableFuture<Integer>();
        var release = new CompletableFuture<Void>();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var winner = executor.submit(() -> transaction(() -> {
                try {
                    first.get();
                    locked.complete(jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class));
                    release.orTimeout(20, TimeUnit.SECONDS).join();
                    return null;
                } catch (RuntimeException | Error error) {
                    locked.completeExceptionally(error);
                    throw error;
                }
            }));
            try {
                int blocker = locked.get(10, TimeUnit.SECONDS);
                var loser = executor.submit(second);
                awaitBlockedBy(blocker, loser);
                release.complete(null);
                winner.get(10, TimeUnit.SECONDS);
                try {
                    loser.get(10, TimeUnit.SECONDS);
                    return null;
                } catch (ExecutionException error) {
                    return error.getCause();
                }
            } finally {
                release.complete(null);
            }
        }
    }

    private void awaitBlockedBy(int blocker, Future<?> waiting) throws TimeoutException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        do {
            boolean blocked = Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM pg_stat_activity p WHERE ? = ANY(pg_blocking_pids(p.pid)))
                    """, Boolean.class, blocker));
            if (blocked) {
                return;
            }
            assertThat(waiting.isDone()).as("second transaction must wait on the PostgreSQL row lock").isFalse();
        } while (System.nanoTime() < deadline);
        throw new TimeoutException("PostgreSQL did not report the expected lock wait");
    }

    private void registerAccount(long userId) {
        payoutAccounts.save(userId, new SaveCommand("국민은행", "110123456789", "테스트"));
    }

    private long insertUser() {
        long id = jdbc.queryForObject("""
                INSERT INTO users(username, display_name, profile_image_url) VALUES (?, 'Creator Fixture', 'https://example.com/profile')
                RETURNING id
                """, Long.class, "creator" + UUID.randomUUID().toString().substring(0, 8));
        users.add(id);
        return id;
    }

    private long insertAdmin(String role, String status) {
        long id = jdbc.queryForObject("""
                INSERT INTO admins(username, password_hash, role, status) VALUES (?, 'test-only', ?, ?) RETURNING id
                """, Long.class, "creator-" + UUID.randomUUID(), role, status);
        admins.add(id);
        return id;
    }

    private void requestWithdrawal(long user) {
        withdrawals.requestWithdrawal(user, "PRIVACY", null);
    }

    private void ageWithdrawal(long user) {
        jdbc.update("UPDATE users SET withdrawal_requested_at = ? WHERE id = ?", now().minusDays(31), user);
    }

    private void setStatus(long user, String status) {
        jdbc.update("UPDATE users SET status = ? WHERE id = ?", status, user);
    }

    private void dropConstraint(String table, String constraint) {
        jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT " + constraint);
    }

    private <T> T transaction(Supplier<T> work) {
        return new TransactionTemplate(transactions).execute(status -> work.get());
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private CreatorApplication draft(long user) {
        return CreatorApplication.submit(user, FORM.category(), FORM.intro(), FORM.plan(), FORM.channelUrl(), now());
    }

    private static ReviewCommand decision(UUID publicId, boolean approve) {
        return new ReviewCommand(publicId, approve, approve ? null : "\u00A0" + REASON + "\t");
    }

    private static void assertError(ErrorCode code, ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }

    private static void assertLoser(Throwable error, ErrorCode code) {
        assertThat(error).isInstanceOfSatisfying(BusinessException.class,
                business -> assertThat(business.getErrorCode()).isEqualTo(code));
    }
}
