package com.pickong.inquiry.application.dto;

import com.pickong.inquiry.domain.vo.InquiryStatus;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.time.OffsetDateTime;
import java.util.UUID;

/** 회원이 보는 문의. id는 공개 id */
public record InquiryView(UUID id, InquiryType type, String content, InquiryStatus status,
                          OffsetDateTime createdAt, OffsetDateTime processedAt) {
}
