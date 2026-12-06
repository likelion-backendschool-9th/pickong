package com.pickong.moderation.adapter.in.web.response;

import com.pickong.moderation.application.dto.ReportReceipt;
import java.time.OffsetDateTime;

/**
 * 회원 신고 접수 결과. 스냅샷과 작성자 정보는 넣지 않습니다. 게시물은 화면 값 POST입니다.
 *
 * @param targetId 요청에 보낸 대상 id 그대로 (게시물은 공개 id, 댓글은 댓글 id). 게시물 내부 id는 내보내지 않음 (#200)
 */
public record CreateReportResponse(
        long id,
        String targetType,
        String targetId,
        String reason,
        String status,
        OffsetDateTime createdAt) {

    public static CreateReportResponse from(ReportReceipt receipt, String targetId) {
        String targetType = "FEED".equals(receipt.targetType()) ? "POST" : receipt.targetType();
        return new CreateReportResponse(
                receipt.id(), targetType, targetId, receipt.reason(), receipt.status(), receipt.createdAt());
    }
}
