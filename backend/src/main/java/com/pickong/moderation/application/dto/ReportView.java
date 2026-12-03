package com.pickong.moderation.application.dto;

import com.pickong.moderation.domain.model.Report;
import java.util.List;

/** 관리자 목록 한 줄. 신고와, 따로 조회한 미리보기 · 회원 표시 정보입니다. */
public record ReportView(
        Report report,
        ReportTargetPreview target,
        ReportPartyView reportedUser,
        ReportPartyView reporter,
        List<ReportEvidenceImage> evidenceImages) {

    /**
     * @param evidenceImages 신고 증거 사진의 서명 주소와 [사진 n] 번호 (#362, 번호 순). 없으면 빈 목록
     */
    public ReportView {
        evidenceImages = evidenceImages == null ? List.of() : List.copyOf(evidenceImages);
    }
}
