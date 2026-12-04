package com.pickong.moderation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.feed.application.port.in.FeedModerationUseCase;
import com.pickong.media.application.port.in.MediaDownloadUseCase;
import com.pickong.moderation.application.dto.SanctionCommand;
import com.pickong.moderation.application.port.in.SanctionUseCase;
import com.pickong.moderation.application.dto.ReportDismissal;
import com.pickong.moderation.application.dto.ReportPartyView;
import com.pickong.moderation.application.dto.ReportTargetPreview;
import com.pickong.moderation.application.dto.ReportTargetVisibility;
import com.pickong.moderation.application.dto.ReportView;
import com.pickong.moderation.application.port.in.ReportAdminUseCase;
import com.pickong.moderation.application.port.out.ReportEvidenceMediaPort;
import com.pickong.moderation.application.port.out.ReportPartyLookupPort;
import com.pickong.moderation.application.port.out.ReportPersistencePort;
import com.pickong.moderation.application.port.out.ReportTargetPreviewPort;
import com.pickong.moderation.domain.ModerationErrorCode;
import com.pickong.moderation.domain.ReportRules;
import com.pickong.moderation.domain.model.Report;
import com.pickong.moderation.domain.vo.ReportAction;
import com.pickong.moderation.domain.vo.ReportStatus;
import com.pickong.feed.application.port.in.FeedEvidenceQueryUseCase;
import com.pickong.moderation.application.dto.ReportEvidenceImage;
import com.pickong.moderation.application.dto.ReportEvidenceKey;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 선택 신고 잠금 → 공통 제재/콘텐츠 포트 → 선택 신고 완료. 모든 업무 변경은 같은 트랜잭션입니다.
 */
@Service
@Transactional(readOnly = true)
public class ReportAdminService implements ReportAdminUseCase {

    private final ReportPersistencePort reports;
    private final ReportTargetPreviewPort previews;
    private final ReportPartyLookupPort parties;
    private final Clock clock;
    private final SanctionUseCase sanctions;
    private final FeedModerationUseCase contents;
    private final AdminActionLogUseCase logs;
    // 신고 증거 사진 (#362): report_media의 storage key → media가 서명 주소로 바꿈 (moderation → media, blueprint 6.2)
    private final ReportEvidenceMediaPort evidenceMedia;
    private final MediaDownloadUseCase mediaDownload;
    private final FeedEvidenceQueryUseCase feedEvidence;

    public ReportAdminService(ReportPersistencePort reports, ReportTargetPreviewPort previews,
            ReportPartyLookupPort parties, SanctionUseCase sanctions, FeedModerationUseCase contents,
            AdminActionLogUseCase logs, ReportEvidenceMediaPort evidenceMedia, MediaDownloadUseCase mediaDownload,
            FeedEvidenceQueryUseCase feedEvidence, Clock clock) {
        this.feedEvidence = feedEvidence;
        this.evidenceMedia = evidenceMedia;
        this.mediaDownload = mediaDownload;
        this.reports = reports;
        this.previews = previews;
        this.parties = parties;
        this.clock = clock;
        this.sanctions = sanctions;
        this.contents = contents;
        this.logs = logs;
    }

    @Override
    public List<ReportView> list(String status) {
        return toViews(reports.findByStatus(ReportRules.parseStatus(status)));
    }

    @Override
    @Transactional
    public ReportView resolve(long reportId, long adminId, String action, String memo, String sanctionType) {
        ReportAction parsed = ReportRules.parseAction(action);
        ReportRules.checkSanctionType(parsed, sanctionType);
        String normalizedMemo = ReportRules.normalizeMemo(parsed, memo);
        if (parsed != ReportAction.DISMISS) return resolveAction(reportId, adminId, parsed, normalizedMemo, sanctionType);
        ReportDismissal dismissal = reports.dismissIfPrimaryPending(
                reportId, adminId, normalizedMemo, OffsetDateTime.now(clock));
        Report dismissed = switch (dismissal.kind()) {
            case MISSING -> throw new BusinessException(ModerationErrorCode.REPORT_NOT_FOUND);
            case ALREADY_RESOLVED -> throw new BusinessException(ModerationErrorCode.ALREADY_RESOLVED);
            case DISMISSED -> dismissal.report();
        };
        logs.record(new AdminActionLogEntry(adminId, "DISMISS_REPORT", "REPORT", reportId,
                normalizedMemo, null, reportId, dismissed.getHandledAt()));
        return toViews(List.of(dismissed)).getFirst();
    }

    private ReportView resolveAction(long reportId, long adminId, ReportAction action, String memo, String sanctionType) {
        Report report = reports.findByIdForUpdate(reportId)
                .orElseThrow(() -> new BusinessException(ModerationErrorCode.REPORT_NOT_FOUND));
        if (report.getStatus() != ReportStatus.PENDING) {
            throw new BusinessException(ModerationErrorCode.ALREADY_RESOLVED);
        }
        if (report.getTargetType() == ReportTargetType.COLLECTION) {
            throw new BusinessException(ModerationErrorCode.REPORT_ACTION_NOT_SUPPORTED);
        }
        if (action == ReportAction.SANCTION_USER) {
            ReportTargetPreview target = previews.find(List.of(report), Map.of()).get(reportId);
            Long userId = report.getTargetType() == ReportTargetType.USER ? report.getTargetId()
                    : target == null ? null : target.reportedUserId();
            if (userId == null || userId <= 0) throw new BusinessException(ModerationErrorCode.REPORT_TARGET_NOT_FOUND);
            sanctions.sanction(SanctionCommand.fromAdminType(userId, sanctionType.strip(), memo, adminId, reportId));
        } else {
            switch (report.getTargetType()) {
                case FEED -> contents.setHidden(report.getTargetId(), true, memo, adminId, reportId);
                case COMMENT -> contents.setCommentHidden(report.getTargetId(), true, memo, adminId, reportId);
                default -> throw new BusinessException(ModerationErrorCode.REPORT_TARGET_ACTION_NOT_ALLOWED);
            }
        }
        Report resolved = report.resolve(action, adminId, memo, OffsetDateTime.now(clock));
        if (!reports.resolveIfPending(resolved)) throw new BusinessException(ModerationErrorCode.ALREADY_RESOLVED);
        // 공통 제재/숨김이 이미 로그를 남기므로 여기서 동일 업무 로그를 중복 생성하지 않습니다.
        return toViews(List.of(resolved)).getFirst();
    }

    // 게시물 신고 대상의 지금 글을 항목까지 이어 한 번에 조회 (#362). 스냅샷과 같은 기준으로 비교해야 고치지 않은 글이 수정됨으로 나오지 않음
    private Map<Long, String> feedTexts(List<Report> rows) {
        Set<Long> feedIds = new LinkedHashSet<>();
        for (Report row : rows) {
            if (row.getTargetType() == ReportTargetType.FEED && row.getTargetId() != null) {
                feedIds.add(row.getTargetId());
            }
        }
        if (feedIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, String> texts = new HashMap<>();
        feedEvidence.evidenceOf(feedIds).forEach((id, evidence) -> texts.put(id, evidence.fullText()));
        return texts;
    }

    private List<ReportView> toViews(List<Report> rows) {
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, ReportTargetPreview> targets = previews.find(rows, feedTexts(rows));
        Map<Long, ReportPartyView> people = parties.findByUserIds(userIds(rows, targets));
        Map<Long, List<ReportEvidenceImage>> images = evidenceImages(rows);
        return rows.stream().map(row -> {
            ReportTargetPreview target = row.getId() == null ? null : targets.get(row.getId());
            if (target == null) {
                target = new ReportTargetPreview(
                        "내용을 확인할 수 없어요", null, null, null, null, null, null, ReportTargetVisibility.UNAVAILABLE);
            }
            return new ReportView(row, target, person(people, target.reportedUserId()), person(people, row.getReporterId()),
                    row.getId() == null ? List.of() : images.getOrDefault(row.getId(), List.of()));
        }).toList();
    }

    /**
     * 신고 증거 사진의 서명 주소 (#362). 1. 신고별 storage key를 한 번에 읽음 → 2. 모두 모아 한 번에 서명 → 3. 신고별로 순서대로 나눔
     * 볼 권한은 관리자 화면(관리자 인증)이 이미 확인함. 처리가 끝나 정리된 사진은 빠짐
     */
    private Map<Long, List<ReportEvidenceImage>> evidenceImages(List<Report> rows) {
        List<Long> ids = rows.stream().map(Report::getId).filter(java.util.Objects::nonNull).toList();
        Map<Long, List<ReportEvidenceKey>> keys = evidenceMedia.findStorageKeys(ids);
        if (keys.isEmpty()) {
            return Map.of();
        }
        Map<String, String> urls = mediaDownload.feedPhotoUrls(
                keys.values().stream().flatMap(List::stream).map(ReportEvidenceKey::storageKey).toList());
        Map<Long, List<ReportEvidenceImage>> images = new java.util.HashMap<>();
        keys.forEach((reportId, stored) -> images.put(reportId, stored.stream()
                .filter(key -> urls.get(key.storageKey()) != null)
                .map(key -> new ReportEvidenceImage(urls.get(key.storageKey()), key.order()))
                .toList()));
        return images;
    }

    private static ReportPartyView person(Map<Long, ReportPartyView> people, Long userId) {
        if (userId == null || userId <= 0) {
            return null;
        }
        return people.get(userId);
    }

    private static Set<Long> userIds(List<Report> rows, Map<Long, ReportTargetPreview> targets) {
        Set<Long> ids = new HashSet<>();
        for (Report row : rows) {
            if (row.getReporterId() != null && row.getReporterId() > 0) {
                ids.add(row.getReporterId());
            }
            ReportTargetPreview target = row.getId() == null ? null : targets.get(row.getId());
            if (target != null && target.reportedUserId() != null && target.reportedUserId() > 0) {
                ids.add(target.reportedUserId());
            }
        }
        return ids;
    }
}
