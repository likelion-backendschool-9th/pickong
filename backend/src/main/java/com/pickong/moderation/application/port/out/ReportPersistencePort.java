package com.pickong.moderation.application.port.out;

import com.pickong.moderation.application.dto.ReportDismissal;
import com.pickong.moderation.domain.model.Report;
import com.pickong.moderation.domain.vo.ReportStatus;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.time.OffsetDateTime;
import com.pickong.moderation.application.dto.ReportEvidencePhoto;
import java.util.List;
import java.util.Optional;

/** 신고 저장소. 다른 모듈 테이블은 바꾸지 않습니다. */
public interface ReportPersistencePort {

    Optional<Report> findById(long id);

    Optional<Report> findByIdForUpdate(long id);

    /** 잠근 대기 행의 처리 필드만 조건부 갱신합니다. */
    boolean resolveIfPending(Report resolved);

    /** 같은 신고자 · 대상의 대기 신고가 있는지. 사유는 보지 않습니다. */
    boolean existsPending(long reporterId, ReportTargetType targetType, long targetId);

    /**
     * 대기 신고를 새로 저장합니다. 같은 신고자 · 대상의 대기 신고가 이미 있으면
     * {@code DUPLICATE_REPORT}로 거절합니다. 다른 DB 오류는 그대로 둡니다.
     */
    Report save(Report report);

    /**
     * 신고 증거 사진을 스냅샷 글의 [사진 n] 번호와 함께 기록합니다 (#362, report_media). 같은 트랜잭션에서 신고 저장 뒤에 부릅니다.
     * 처리 대기 신고의 사진은 media의 정리 스케줄러 · 사진 삭제 API가 지우지 않습니다. 사진이 없으면 아무것도 하지 않습니다.
     */
    void saveEvidenceMedia(long reportId, List<ReportEvidencePhoto> photos);

    /** 접수 시각 내림차순, 같으면 id 내림차순. */
    List<Report> findByStatus(ReportStatus status);

    /**
     * 선택한 신고가 아직 대기일 때만 그 신고만 기각합니다.
     * 같은 대상의 다른 신고는 바꾸지 않습니다.
     * 행 잠금으로 같은 신고를 동시에 기각하면 한 번만 성공합니다.
     */
    ReportDismissal dismissIfPrimaryPending(long reportId, long adminId, String memo, OffsetDateTime now);
}
