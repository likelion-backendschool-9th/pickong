package com.pickong.moderation.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.feed.application.dto.FeedEvidence;
import com.pickong.feed.application.port.in.FeedAccessQueryUseCase;
import com.pickong.feed.application.port.in.FeedEvidenceQueryUseCase;
import com.pickong.moderation.application.dto.ReportEvidencePhoto;
import com.pickong.moderation.application.ReportSnapshots;
import com.pickong.moderation.application.dto.ReportCommand;
import com.pickong.moderation.application.dto.ReportReceipt;
import com.pickong.moderation.application.dto.ReportTargetLookup;
import com.pickong.moderation.application.port.in.ReportUseCase;
import com.pickong.moderation.application.port.out.ReportPersistencePort;
import com.pickong.moderation.application.port.out.ReportSnapshotWriter;
import com.pickong.moderation.application.port.out.ReportTargetLookupPort;
import com.pickong.moderation.domain.ModerationErrorCode;
import com.pickong.moderation.domain.ReportRules;
import com.pickong.moderation.domain.model.Report;
import com.pickong.moderation.domain.model.ReportSnapshot;
import com.pickong.moderation.domain.vo.ReportReason;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원 신고 접수. 관리자 목록과 기각은 {@link ReportAdminService}가 담당합니다. */
@Service
@Transactional(readOnly = true)
public class ReportService implements ReportUseCase {

    private final ReportTargetLookupPort targets;
    private final ReportPersistencePort reports;
    private final ReportSnapshotWriter snapshots;
    private final FeedAccessQueryUseCase feedAccess;
    // 게시물 신고의 스냅샷 글: 본문뿐 아니라 사진 한마디, 텍스트 항목까지 (#362)
    private final FeedEvidenceQueryUseCase feedEvidence;
    private final Clock clock;

    public ReportService(ReportTargetLookupPort targets, ReportPersistencePort reports,
            ReportSnapshotWriter snapshots, FeedAccessQueryUseCase feedAccess, FeedEvidenceQueryUseCase feedEvidence,
            Clock clock) {
        this.targets = targets;
        this.reports = reports;
        this.snapshots = snapshots;
        this.feedAccess = feedAccess;
        this.feedEvidence = feedEvidence;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ReportReceipt report(ReportCommand command) {
        if (command.reporterId() <= 0) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        ReportTargetType targetType = ReportRules.reportableTarget(command.targetType(), command.targetId());
        ReportReason reason = ReportReason.parse(command.reason());
        String detail = ReportRules.normalizeDetail(reason, command.detail());
        // 1. 대상 읽기 (없음, 삭제, 숨김이면 404) → 2. 신고자가 그 게시물을 볼 수 있는지 feed 모듈에 물어봄 (댓글은 상위 게시물)
        // → 3. 자기 글이면 400. 2번이 3번보다 먼저라, 볼 수 없는 글의 작성자가 누구인지 SELF_REPORT로 드러나지 않음
        // 2번은 상세 조회와 같은 판단이라 팔로워는 FOLLOWERS 게시물을 신고할 수 있음
        ReportTargetLookup target = targets.findReportable(targetType, command.targetId())
                .orElseThrow(() -> new BusinessException(ModerationErrorCode.REPORT_TARGET_NOT_FOUND));
        if (!feedAccess.isReadableBy(target.feedId(), command.reporterId())) {
            throw new BusinessException(ModerationErrorCode.REPORT_TARGET_NOT_FOUND);
        }
        if (target.authorId() == command.reporterId()) {
            throw new BusinessException(ModerationErrorCode.SELF_REPORT);
        }
        if (reports.existsPending(command.reporterId(), targetType, command.targetId())) {
            throw new BusinessException(ModerationErrorCode.DUPLICATE_REPORT);
        }
        // 4. 스냅샷: 게시물은 feed가 주는 지금 모습(본문 + 한마디 + 텍스트, #362), 댓글은 조회한 본문 그대로
        FeedEvidence evidence = target.targetType() == ReportTargetType.FEED ? feedEvidenceOf(target) : null;
        // 게시물은 항목까지 이은 글과 FEED_ITEMS 형식 표시를 저장해 관리자 화면이 지금 글과 같은 기준으로 비교 (#362)
        ReportSnapshot snapshotValue = evidence == null
                ? ReportSnapshots.from(target)
                : ReportSnapshots.feedItems(target, evidence.fullText());
        String snapshot = snapshots.write(snapshotValue);
        Report saved = reports.save(Report.pending(
                command.reporterId(),
                target.targetType(),
                target.targetId(),
                reason.name(),
                detail,
                snapshot,
                OffsetDateTime.now(clock)));
        // 5. 게시물 사진은 스냅샷에 복사할 수 없어 사진 id를 증거로 기록 (#362). 작성자가 지워도 처리 전까지 보존됨
        if (evidence != null) {
            reports.saveEvidenceMedia(saved.getId(), evidence.items().stream()
                    .filter(item -> item.mediaFileId() != null)
                    .map(item -> new ReportEvidencePhoto(item.mediaFileId(), item.order()))
                    .toList());
        }
        return ReportReceipt.from(saved);
    }

    /**
     * 게시물의 지금 모습 (#362). feeds.content만 읽으면 #308 이후 본문 없이 한마디, 텍스트만 쓴 글이 비어 저장돼서
     * feed의 FeedEvidenceQueryUseCase로 항목과 사진 id까지 받습니다. 검사와 저장 사이에 지워졌으면 404
     */
    private FeedEvidence feedEvidenceOf(ReportTargetLookup target) {
        return feedEvidence.evidenceOf(target.feedId())
                .orElseThrow(() -> new BusinessException(ModerationErrorCode.REPORT_TARGET_NOT_FOUND));
    }
}
