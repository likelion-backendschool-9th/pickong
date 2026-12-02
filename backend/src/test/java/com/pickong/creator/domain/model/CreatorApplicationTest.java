package com.pickong.creator.domain.model;

import static com.pickong.common.error.CommonErrorCode.INVALID_INPUT;
import static com.pickong.creator.domain.CreatorDomainException.Reason.INVALID_SNAPSHOT;
import static com.pickong.creator.domain.CreatorErrorCode.ALREADY_REVIEWED;
import static com.pickong.creator.domain.CreatorErrorCode.CREATOR_APPLICATION_NOT_REVIEWABLE;
import static com.pickong.creator.domain.vo.CreatorApplicationStatus.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.ErrorCode;
import com.pickong.creator.domain.CreatorDomainException;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class CreatorApplicationTest {

    private static final OffsetDateTime SUBMITTED = OffsetDateTime.parse("2026-12-01T10:00:00+09:00");
    private static final OffsetDateTime REVIEWED = SUBMITTED.plusMinutes(20);
    private static final OffsetDateTime REDACTED = SUBMITTED.plusDays(1);
    private static final UUID PUBLIC_ID = UUID.fromString("b39654fd-f513-42c2-ba57-3fbd12df6275");
    private static final String INTRO = "여행 기록을 꾸준히 남깁니다";
    private static final String PLAN = "동네 지도";

    @Test
    void submitsANewPendingRoundWithNoReviewOrRedactionMetadata() {
        var application = CreatorApplication.submit(7L, "CAFE", " \t" + INTRO + "\n", "\u00a0" + PLAN + " ", null,
                SUBMITTED);

        assertThat(application.getId()).isNull();
        assertThat(application.getPublicId()).isNotNull();
        assertThat(application.getUserId()).isEqualTo(7L);
        assertThat(application.getCategory()).isEqualTo(CreatorApplicationCategory.CAFE);
        assertThat(application.getIntro()).isEqualTo(INTRO);
        assertThat(application.getPlan()).isEqualTo(PLAN);
        assertThat(application.getSubmittedAt()).isEqualTo(SUBMITTED);
        assertPendingWithoutReview(application);
    }

    @Test
    void requiresAPositiveMemberAndSubmissionTime() {
        for (Long member : new Long[]{null, 0L, -1L}) {
            failsWith(INVALID_INPUT, () -> CreatorApplication.submit(member, "CAFE", INTRO, PLAN, null, SUBMITTED));
        }
        failsWith(INVALID_INPUT, () -> CreatorApplication.submit(7L, "CAFE", INTRO, PLAN, null, null));
    }

    @ParameterizedTest
    @EnumSource(CreatorApplicationCategory.class)
    void acceptsEveryCategoryInTheV39Contract(CreatorApplicationCategory category) {
        assertThat(CreatorApplication.submit(7L, category.name(), INTRO, PLAN, null, SUBMITTED).getCategory())
                .isEqualTo(category);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "cafe", "SPORTS"})
    void rejectsMissingOrUnsupportedCategory(String category) {
        failsWith(INVALID_INPUT, () -> CreatorApplication.submit(7L, category, INTRO, PLAN, null, SUBMITTED));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\u3000\u00a0\t\u0085", "가나다라마바사아자\u3000"})
    void rejectsMissingBlankOrShortIntroduction(String intro) {
        failsWith(INVALID_INPUT, () -> CreatorApplication.submit(7L, "CAFE", intro, PLAN, null, SUBMITTED));
    }

    @Test
    void usesTheExistingFrontendUtf16LengthForIntroductions() {
        String tenKoreanCharacters = "가나다라마바사아자차";
        String fiveSupplementaryCharacters = "🙂".repeat(5);
        for (String intro : new String[]{tenKoreanCharacters, fiveSupplementaryCharacters}) {
            assertThat(CreatorApplication.submit(7L, "CAFE", " " + intro + " ", PLAN, null, SUBMITTED).getIntro())
                    .isEqualTo(intro);
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\t\n\u00a0\u0085"})
    void rejectsMissingOrBlankPlan(String plan) {
        failsWith(INVALID_INPUT, () -> CreatorApplication.submit(7L, "CAFE", INTRO, plan, null, SUBMITTED));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\u00a0\t\u3000"})
    void treatsOmittedOrBlankChannelAsAbsent(String value) {
        assertThat(submitWithChannel(value).getChannelUrl()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://example.com:8080/creator", "https://example.com/channel?q=coffee",
            "HTTPS://example.com/channel", "http://[::1]/channel"})
    void acceptsAbsoluteHttpUrlsAndTrimsTheirEdges(String value) {
        assertThat(submitWithChannel("\t" + value + "\u00a0").getChannelUrl()).isEqualTo(value);
    }

    @ParameterizedTest
    @ValueSource(strings = {"javascript:alert(1)", "data:text/plain,hello", "file:///tmp/channel",
            "ftp://example.com/channel", "example.com/channel", "//example.com/channel", "/channel",
            "http:///channel", "https:example.com", "https://bad host/channel", "https://bad_host/channel",
            "https://example.com:65536", "https://example.com:abc", "https://example.com/%zz"})
    void rejectsNonHttpRelativeHostlessOrMalformedUrls(String value) {
        failsWith(INVALID_INPUT, () -> submitWithChannel(value));
    }

    @Test
    void approvesPendingRoundWithItsIdentityAndOriginalContentIntact() {
        var existing = pending();
        var approved = existing.approve(23L, REVIEWED);

        assertThat(approved.getStatus()).isEqualTo(APPROVED);
        assertThat(approved.getReviewerAdminId()).isEqualTo(23L);
        assertThat(approved.getReviewedAt()).isEqualTo(REVIEWED);
        assertThat(approved.getRejectionReason()).isNull();
        assertThat(approved.getRedactedAt()).isNull();
        assertOriginalContent(approved);
        assertPendingWithoutReview(existing);
    }

    @Test
    void rejectsPendingRoundWithTheActorTimeAndNormalizedReason() {
        var application = pending();
        String reason = "내용을 보완해 주세요.\n사진  두 장 🙂";
        var rejected = application.reject(23L, SUBMITTED, "\u0085\u00a0\t" + reason + "\n\u3000");

        assertThat(rejected.getStatus()).isEqualTo(REJECTED);
        assertThat(rejected.getReviewerAdminId()).isEqualTo(23L);
        assertThat(rejected.getReviewedAt()).isEqualTo(SUBMITTED);
        assertThat(rejected.getRejectionReason()).isEqualTo(reason);
        assertThat(rejected.getRedactedAt()).isNull();
        assertOriginalContent(rejected);
        assertPendingWithoutReview(application);
    }

    @Test
    void rejectsAllFourAttemptsToReviewACompletedRound() {
        var approved = pending().approve(23L, REVIEWED);
        var rejected = pending().reject(23L, REVIEWED, "보완 필요");
        for (var completed : new CreatorApplication[]{approved, rejected}) {
            failsWith(ALREADY_REVIEWED, () -> completed.approve(24L, REVIEWED));
            failsWith(ALREADY_REVIEWED, () -> completed.reject(24L, REVIEWED, "새 사유"));
            assertThat(completed.getReviewerAdminId()).isEqualTo(23L);
        }
    }

    @Test
    void requiresPositiveReviewerAndReviewAtOrAfterSubmissionForBothDecisions() {
        var application = pending();
        for (Long reviewer : new Long[]{null, 0L, -1L}) {
            failsWith(INVALID_INPUT, () -> application.approve(reviewer, REVIEWED));
            failsWith(INVALID_INPUT, () -> application.reject(reviewer, REVIEWED, "사유"));
        }
        for (OffsetDateTime time : new OffsetDateTime[]{null, SUBMITTED.minusNanos(1)}) {
            failsWith(INVALID_INPUT, () -> application.approve(23L, time));
            failsWith(INVALID_INPUT, () -> application.reject(23L, time, "사유"));
        }
        assertPendingWithoutReview(application);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" \t\n", "\u00a0\u0085\u2009\u3000"})
    void rejectsNullEmptyOrUnicodeWhitespaceReasonsWithoutChangingTheRound(String reason) {
        var application = pending();
        failsWith(INVALID_INPUT, () -> application.reject(23L, REVIEWED, reason));
        assertPendingWithoutReview(application);
        assertOriginalContent(application);
    }

    @Test
    void countsReasonCodePointsAfterNormalizingAndNeverTruncatesTheReason() {
        var application = pending();
        String reason = "한".repeat(100) + "🙂".repeat(50) + "𐐀".repeat(50);
        assertThat(reason.length()).isGreaterThan(200);
        assertThat(application.reject(23L, REVIEWED, "\u00a0" + reason + "\u3000").getRejectionReason())
                .isEqualTo(reason);
        failsWith(INVALID_INPUT, () -> application.reject(23L, REVIEWED, reason + "🙂"));
        assertPendingWithoutReview(application);
        assertOriginalContent(application);
    }

    @Test
    void resubmitsAsAnIndependentRoundAndPreservesEarlierRejection() {
        var rejected = pending().reject(23L, REVIEWED, "보완 필요");
        var next = CreatorApplication.submit(rejected.getUserId(), "FOOD", INTRO, PLAN, null, REVIEWED.plusMinutes(1));

        assertThat(next.getId()).isNull();
        assertThat(next.getUserId()).isEqualTo(rejected.getUserId());
        assertThat(next.getPublicId()).isNotEqualTo(rejected.getPublicId());
        assertPendingWithoutReview(next);
        assertOriginalContent(rejected);
        assertThat(rejected.getStatus()).isEqualTo(REJECTED);
        assertThat(rejected.getReviewerAdminId()).isEqualTo(23L);
        assertThat(rejected.getReviewedAt()).isEqualTo(REVIEWED);
        assertThat(rejected.getRejectionReason()).isEqualTo("보완 필요");
    }

    @Test
    void restoresPendingAndRejectedRedactedRoundsKeepingTheirIdentityAndReviewMetadata() {
        var pending = CreatorApplication.restore(9L, PUBLIC_ID, 7L, CreatorApplicationCategory.CAFE,
                null, null, null, PENDING, SUBMITTED, null, null, null, REDACTED);
        var rejected = CreatorApplication.restore(9L, PUBLIC_ID, 7L, null,
                null, null, null, REJECTED, SUBMITTED, 23L, REVIEWED, null, REDACTED);

        assertThat(pending).extracting(CreatorApplication::getStatus, CreatorApplication::getCategory,
                CreatorApplication::getRedactedAt).containsExactly(PENDING, CreatorApplicationCategory.CAFE, REDACTED);
        assertThat(rejected.isRedacted()).isTrue();
        assertThat(rejected).extracting(CreatorApplication::getId, CreatorApplication::getPublicId,
                CreatorApplication::getUserId, CreatorApplication::getStatus, CreatorApplication::getSubmittedAt,
                CreatorApplication::getReviewerAdminId, CreatorApplication::getReviewedAt)
                .containsExactly(9L, PUBLIC_ID, 7L, REJECTED, SUBMITTED, 23L, REVIEWED);
        assertThat(rejected.getIntro()).isNull();
        assertThat(rejected.getPlan()).isNull();
        assertThat(rejected.getChannelUrl()).isNull();
        assertThat(rejected.getRejectionReason()).isNull();
        failsWith(CREATOR_APPLICATION_NOT_REVIEWABLE, () -> pending.approve(24L, REDACTED));
        failsWith(CREATOR_APPLICATION_NOT_REVIEWABLE, () -> pending.reject(24L, REDACTED, "새 사유"));
    }

    @Test
    void rejectsRestoredRowsThatViolateV39RedactionOrReviewInvariants() {
        failsWith(INVALID_SNAPSHOT, () -> CreatorApplication.restore(9L, PUBLIC_ID, 7L, null,
                INTRO, null, null, PENDING, SUBMITTED, null, null, null, REDACTED));
        failsWith(INVALID_SNAPSHOT, () -> CreatorApplication.restore(9L, PUBLIC_ID, 7L, null,
                null, null, null, REJECTED, SUBMITTED, 23L, REVIEWED, "원문", REDACTED));
        failsWith(INVALID_SNAPSHOT, () -> CreatorApplication.restore(9L, PUBLIC_ID, 7L, null,
                null, null, null, REJECTED, SUBMITTED, 23L, REVIEWED, null, SUBMITTED));
        failsWith(INVALID_SNAPSHOT, () -> CreatorApplication.restore(9L, PUBLIC_ID, 7L, CreatorApplicationCategory.CAFE,
                INTRO, PLAN, null, REJECTED, SUBMITTED, 23L, REVIEWED, null, null));
        failsWith(INVALID_SNAPSHOT, () -> CreatorApplication.restore(9L, PUBLIC_ID, 7L, CreatorApplicationCategory.CAFE,
                INTRO, PLAN, null, APPROVED, SUBMITTED, null, REVIEWED, null, null));
    }

    @Test
    void restoresExistingTextWithoutReapplyingNewSubmissionLengthOrNormalization() {
        var application = CreatorApplication.restore(9L, PUBLIC_ID, 7L, CreatorApplicationCategory.CAFE,
                " 짧음 ", PLAN, null, REJECTED, SUBMITTED, 23L, REVIEWED, " 기존 사유 ", null);
        assertThat(application.getIntro()).isEqualTo(" 짧음 ");
        assertThat(application.getRejectionReason()).isEqualTo(" 기존 사유 ");
    }

    private static CreatorApplication submitWithChannel(String channel) {
        return CreatorApplication.submit(7L, "CAFE", INTRO, PLAN, channel, SUBMITTED);
    }

    private static CreatorApplication pending() {
        return CreatorApplication.restore(9L, PUBLIC_ID, 7L, CreatorApplicationCategory.CAFE,
                INTRO, PLAN, "https://example.com/channel", PENDING, SUBMITTED, null, null, null, null);
    }

    private static void assertPendingWithoutReview(CreatorApplication application) {
        assertThat(application.getStatus()).isEqualTo(PENDING);
        assertThat(application.getReviewerAdminId()).isNull();
        assertThat(application.getReviewedAt()).isNull();
        assertThat(application.getRejectionReason()).isNull();
        assertThat(application.getRedactedAt()).isNull();
    }

    private static void assertOriginalContent(CreatorApplication application) {
        assertThat(application).extracting(CreatorApplication::getId, CreatorApplication::getPublicId,
                CreatorApplication::getUserId, CreatorApplication::getCategory, CreatorApplication::getIntro,
                CreatorApplication::getPlan, CreatorApplication::getChannelUrl, CreatorApplication::getSubmittedAt)
                .containsExactly(9L, PUBLIC_ID, 7L, CreatorApplicationCategory.CAFE, INTRO, PLAN,
                        "https://example.com/channel", SUBMITTED);
    }

    private static void failsWith(ErrorCode code, ThrowingCallable operation) {
        assertThatThrownBy(operation).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(code));
    }

    private static void failsWith(CreatorDomainException.Reason reason, ThrowingCallable operation) {
        assertThatThrownBy(operation).isInstanceOfSatisfying(CreatorDomainException.class,
                error -> assertThat(error.getReason()).isEqualTo(reason));
    }
}
