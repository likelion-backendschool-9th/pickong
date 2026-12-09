package com.pickong.inquiry.adapter.in.web.request;

import com.pickong.inquiry.domain.vo.InquiryIssueKind;
import com.pickong.inquiry.domain.vo.InquiryRootCause;

/** 운영팀이 선택한 고객 문제 종류와 원인 */
public record ClassifyInquiryRequest(InquiryIssueKind issueKind, InquiryRootCause rootCause) {
}
