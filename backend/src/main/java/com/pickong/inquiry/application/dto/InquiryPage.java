package com.pickong.inquiry.application.dto;

import java.util.List;

/** 본인 문의 한 쪽(20건) */
public record InquiryPage(List<InquiryView> items, boolean hasNext) {
}
