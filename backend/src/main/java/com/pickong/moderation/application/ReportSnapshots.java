package com.pickong.moderation.application;

import com.pickong.moderation.application.dto.ReportTargetLookup;
import com.pickong.moderation.domain.model.ReportSnapshot;
import com.pickong.moderation.domain.vo.ReportTargetType;

/** 조회한 게시물 · 댓글로 신고 당시 스냅샷을 만듭니다. */
public final class ReportSnapshots {

    private ReportSnapshots() {
    }

    /** 조회한 대상의 본문 그대로 (댓글) */
    public static ReportSnapshot from(ReportTargetLookup target) {
        if (target == null || (target.targetType() != ReportTargetType.FEED && target.targetType() != ReportTargetType.COMMENT)) {
            throw new IllegalArgumentException("게시물 또는 댓글만 스냅샷을 만듭니다.");
        }
        return ReportSnapshot.full(target.text(), target.authorId());
    }

    /** 게시물: 조회한 대상의 작성자로, 글은 feed가 이어 준 본문 + 항목 줄 (#362) */
    public static ReportSnapshot feedItems(ReportTargetLookup target, String fullText) {
        if (target == null || target.targetType() != ReportTargetType.FEED) {
            throw new IllegalArgumentException("게시물만 항목 줄이 있는 스냅샷을 만듭니다.");
        }
        return ReportSnapshot.feedItems(fullText, target.authorId());
    }
}
