package com.pickong.moderation.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.argThat;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.FeedEvidence;
import com.pickong.feed.application.port.in.FeedEvidenceQueryUseCase;
import com.pickong.moderation.application.dto.ReportDismissal;
import com.pickong.moderation.application.dto.ReportEvidenceImage;
import com.pickong.moderation.application.dto.ReportEvidenceKey;
import com.pickong.moderation.application.dto.ReportEvidencePhoto;
import com.pickong.moderation.application.port.in.SanctionUseCase;
import com.pickong.feed.application.port.in.FeedModerationUseCase;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.moderation.application.dto.ReportTargetPreview;
import com.pickong.moderation.application.dto.ReportTargetVisibility;
import com.pickong.moderation.application.dto.ReportView;
import com.pickong.moderation.application.port.out.ReportPersistencePort;
import com.pickong.moderation.domain.ModerationErrorCode;
import com.pickong.moderation.domain.model.Report;
import com.pickong.moderation.domain.vo.ReportStatus;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 신고 원문 보존과 선택 행 처리, 공통 포트 호출을 확인합니다. */
class ReportAdminServiceTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-24T05:00:00Z");

    private final FakeReports reports = new FakeReports();
    private final SanctionUseCase sanctions = mock(SanctionUseCase.class);
    private final FeedModerationUseCase contents = mock(FeedModerationUseCase.class);
    private final AdminActionLogUseCase logs = mock(AdminActionLogUseCase.class);
    private final FeedEvidenceQueryUseCase feedEvidence = mock(FeedEvidenceQueryUseCase.class);
    private final ReportAdminService service = new ReportAdminService(
            reports, (request, feedTexts) -> Map.of(4L, new ReportTargetPreview("본문", null, null, 8L, null, null, null, ReportTargetVisibility.LIVE)), request -> Map.of(),
            sanctions, contents, logs, reportIds -> Map.of(), new FakeDownload(), feedEvidence,
            Clock.fixed(Instant.parse("2026-11-24T05:00:00Z"), ZoneOffset.UTC));

    @BeforeEach
    void pendingReport() {
        reports.current = pending();
    }

    @Test
    @DisplayName("기각만 저장소에 넘긴다")
    void dismissCallsStore() {
        service.resolve(4L, 7L, "DISMISS", " 문제 없음 ", null);

        assertThat(reports.dismissCalls).isEqualTo(1);
        assertThat(reports.lastMemo).isEqualTo("문제 없음");
        assertThat(reports.lastAdminId).isEqualTo(7L);
    }

    @Test
    @DisplayName("숨김과 제재는 공통 포트에 원인 신고를 전달하고 선택 신고만 처리한다")
    void commonActionsResolveSelectedReport() {
        service.resolve(4L, 7L, "HIDE_CONTENT", "스팸", null);
        verify(contents).setHidden(9L, true, "스팸", 7L, 4L);
        assertThat(reports.current.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        reports.current = pending();
        service.resolve(4L, 7L, "SANCTION_USER", "반복", "BAN");
        verify(sanctions).sanction(argThat(command -> command.userId() == 8 && command.adminId() == 7
                && command.sourceReportId() == 4 && command.type().name().equals("BAN")));
        assertThat(reports.dismissCalls).isZero();
        assertThat(reports.current.getStatus()).isEqualTo(ReportStatus.RESOLVED);
        verifyNoInteractions(logs); // 업무 포트가 이미 작업 기록을 담당합니다.
    }

    @Test
    @DisplayName("이미 처리된 신고의 숨김 요청도 완료로 덮지 않고 409이다")
    void unsupportedOnResolvedIsConflict() {
        reports.current = pending().dismiss(3L, "이전", NOW.minusHours(1));

        assertCode(() -> service.resolve(4L, 7L, "HIDE_CONTENT", "스팸", null), ModerationErrorCode.ALREADY_RESOLVED);
        assertThat(reports.dismissCalls).isZero();
        assertThat(reports.current.getHandledBy()).isEqualTo(3L);
    }

    @Test
    @DisplayName("사유와 제재 종류가 잘못되면 저장소에 기각을 호출하지 않는다")
    void invalidRequestDoesNotDismiss() {
        assertCode(() -> service.resolve(4L, 7L, "HIDE_CONTENT", "  ", null), ModerationErrorCode.RESOLUTION_MEMO_REQUIRED);
        assertCode(() -> service.resolve(4L, 7L, "DISMISS", "가".repeat(201), null), ModerationErrorCode.RESOLUTION_MEMO_TOO_LONG);
        assertCode(() -> service.resolve(4L, 7L, "SANCTION_USER", "사유", "WEEK"), ModerationErrorCode.INVALID_SANCTION_TYPE);
        assertCode(() -> service.resolve(4L, 7L, "DISMISS", null, "BAN"), ModerationErrorCode.SANCTION_TYPE_NOT_ALLOWED);
        assertCode(() -> service.resolve(4L, 7L, "NOPE", null, null), ModerationErrorCode.INVALID_REPORT_ACTION);
        assertThat(reports.dismissCalls).isZero();
    }

    @Test
    @DisplayName("증거 사진은 신고별로 스냅샷 순서대로 서명 주소가 되고, 사진이 없는 신고는 빈 목록 (#362)")
    void evidenceImagesPerReport() {
        Report withPhotos = report(11L, "사진 글", NOW);
        Report withoutPhotos = report(10L, "글만", NOW.minusHours(1));
        reports.rows = List.of(withPhotos, withoutPhotos);
        ReportAdminService withEvidence = new ReportAdminService(
                reports,
                (request, feedTexts) -> Map.of(
                        11L, new ReportTargetPreview("사진 글", null, null, 8L, null, null, null, ReportTargetVisibility.LIVE),
                        10L, new ReportTargetPreview("글만", null, null, 8L, null, null, null, ReportTargetVisibility.LIVE)),
                request -> Map.of(),
                sanctions, contents, logs,
                reportIds -> Map.of(11L, List.of(
                        new ReportEvidenceKey("feeds/b.webp", 1), new ReportEvidenceKey("feeds/a.webp", 3))), new FakeDownload(), feedEvidence,
                Clock.fixed(Instant.parse("2026-11-24T05:00:00Z"), ZoneOffset.UTC));

        List<ReportView> views = withEvidence.list("PENDING");

        assertThat(views).extracting(view -> view.report().getId(), ReportView::evidenceImages).containsExactly(
                Tuple.tuple(11L, List.of(
                        new ReportEvidenceImage("signed:feeds/b.webp", 1), new ReportEvidenceImage("signed:feeds/a.webp", 3))),
                Tuple.tuple(10L, List.of()));
    }

    @Test
    @DisplayName("목록은 게시물 신고 대상의 항목까지 이은 지금 글을 한 번에 받아 미리보기에 넘긴다")
    void listPassesFeedFullTexts() {
        reports.rows = List.of(report(11L, "본문", NOW), report(10L, "본문", NOW.minusHours(2)));
        when(feedEvidence.evidenceOf(Set.of(9L))).thenReturn(Map.of(9L, new FeedEvidence("본문",
                List.of(new FeedEvidence.Item(FeedEvidence.Kind.NOTE, 1, "항목", null)))));
        List<Map<Long, String>> received = new ArrayList<>();
        ReportAdminService withTexts = new ReportAdminService(
                reports, (request, feedTexts) -> {
                    received.add(feedTexts);
                    return Map.of();
                }, request -> Map.of(),
                sanctions, contents, logs, reportIds -> Map.of(), new FakeDownload(), feedEvidence,
                Clock.fixed(Instant.parse("2026-11-24T05:00:00Z"), ZoneOffset.UTC));

        withTexts.list("PENDING");

        verify(feedEvidence, times(1)).evidenceOf(Set.of(9L));
        assertThat(received).containsExactly(Map.of(9L, "본문\n\n[텍스트 1] 항목"));
    }

    @Test
    @DisplayName("같은 대상의 신고도 각자의 미리보기를 유지한다")
    void listKeepsPreviewPerReport() {
        Report newer = report(11L, "수정된 글", NOW);
        Report older = report(10L, "욕설", NOW.minusHours(2));
        reports.rows = List.of(newer, older);
        ReportAdminService perReport = new ReportAdminService(
                reports,
                (request, feedTexts) -> Map.of(
                        11L, new ReportTargetPreview("수정된 글", null, null, 8L, null, null, null, ReportTargetVisibility.LIVE),
                        10L, new ReportTargetPreview(
                                "욕설", "https://example.com/old.jpg", null, 8L, null, null, null, ReportTargetVisibility.LIVE)),
                request -> Map.of(),
                sanctions, contents, logs, reportIds -> Map.of(), new FakeDownload(), feedEvidence,
                Clock.fixed(Instant.parse("2026-11-24T05:00:00Z"), ZoneOffset.UTC));

        List<ReportView> views = perReport.list("PENDING");

        assertThat(views)
                .extracting(view -> view.report().getId(), view -> view.target().text(), view -> view.target().imageUrl())
                .containsExactly(
                        Tuple.tuple(11L, "수정된 글", null),
                        Tuple.tuple(10L, "욕설", "https://example.com/old.jpg"));
    }

    @Test
    @DisplayName("없는 신고는 404이고 빈 목록은 빈 배열이다")
    void missingAndEmpty() {
        reports.current = null;
        assertCode(() -> service.resolve(9L, 7L, "DISMISS", null, null), ModerationErrorCode.REPORT_NOT_FOUND);
        reports.rows = List.of();
        assertThat(service.list("PENDING")).isEmpty();
        assertCode(() -> service.list("OPEN"), ModerationErrorCode.INVALID_REPORT_STATUS);
    }

    private static void assertCode(Runnable call, ModerationErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(BusinessException.class)
                .extracting(exception -> ((BusinessException) exception).getErrorCode())
                .isEqualTo(code);
    }

    private static Report pending() {
        return report(4L, null, NOW);
    }

    private static Report report(long id, String snapshot, OffsetDateTime createdAt) {
        return Report.builder()
                .id(id)
                .reporterId(2L)
                .targetType(ReportTargetType.FEED)
                .targetId(9L)
                .reason("SPAM")
                .status(ReportStatus.PENDING)
                .snapshot(snapshot)
                .createdAt(createdAt)
                .build();
    }

    private static final class FakeReports implements ReportPersistencePort {
        private Report current;
        private List<Report> rows = new ArrayList<>();
        private int dismissCalls;
        private String lastMemo;
        private long lastAdminId;

        @Override
        public Optional<Report> findByIdForUpdate(long id) { return findById(id); }

        @Override
        public boolean resolveIfPending(Report resolved) {
            if (current == null || current.getStatus() != ReportStatus.PENDING) return false;
            current = resolved;
            return true;
        }

        @Override
        public Optional<Report> findById(long id) {
            if (current == null || !current.getId().equals(id)) {
                return Optional.empty();
            }
            return Optional.of(current);
        }

        @Override
        public List<Report> findByStatus(ReportStatus status) {
            return rows.stream().filter(report -> report.getStatus() == status).toList();
        }

        @Override
        public ReportDismissal dismissIfPrimaryPending(long reportId, long adminId, String memo, OffsetDateTime now) {
            if (current == null || !current.getId().equals(reportId)) {
                return ReportDismissal.missing();
            }
            dismissCalls++;
            lastMemo = memo;
            lastAdminId = adminId;
            Report dismissed = current.dismiss(adminId, memo, now);
            current = dismissed;
            return ReportDismissal.dismissed(dismissed);
        }

        @Override
        public boolean existsPending(long reporterId, ReportTargetType targetType, long targetId) {
            return false;
        }

        @Override
        public Report save(Report report) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void saveEvidenceMedia(long reportId, List<ReportEvidencePhoto> photos) {
            throw new UnsupportedOperationException();
        }
    }

    /** 게시물 사진 서명만 흉내 (storage key 앞에 signed:) */
    private static final class FakeDownload implements com.pickong.media.application.port.in.MediaDownloadUseCase {
        @Override
        public com.pickong.media.application.dto.PrivateMediaLink privateDownloadUrl(Long mediaId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Map<String, String> feedPhotoUrls(java.util.Collection<String> storageKeys) {
            Map<String, String> urls = new java.util.HashMap<>();
            storageKeys.forEach(key -> urls.put(key, "signed:" + key));
            return urls;
        }

        @Override
        public Map<String, String> savedPlacePhotoUrls(java.util.Collection<String> storageKeys) {
            throw new UnsupportedOperationException();
        }
    }
}
