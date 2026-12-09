package com.pickong.inquiry.application.dto;

import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.OffsetDateTime;
import java.util.UUID;

/** 관리자가 보는 문의. 접수한 회원의 아이디를 함께 보여 줌 */
public record AdminInquiryView(UUID id, InquiryType type, String content, InquiryStatus status, String username,
                               OffsetDateTime createdAt, OffsetDateTime processedAt,
                               InquiryIssueKind issueKind, InquiryRootCause rootCause,
                               java.util.UUID improvementId) {
}
