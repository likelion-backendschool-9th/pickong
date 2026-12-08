package com.pickong.inquiry.domain.vo;

/** 문의 상태. 접수 중에서만 처리 완료나 취소로 바뀜 */
public enum InquiryStatus {
    PENDING, RESOLVED, CANCELLED
}
