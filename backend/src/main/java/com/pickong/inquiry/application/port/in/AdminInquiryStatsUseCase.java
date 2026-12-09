package com.pickong.inquiry.application.port.in;

import com.pickong.inquiry.application.dto.InquiryStats;

/** 관리자 VOC 분석 */
public interface AdminInquiryStatsUseCase {

    /** 최근 days일(오늘 포함, 한국 시간). days는 7, 30, 90만 허용하고 그 밖이면 400 */
    InquiryStats stats(int days);
}
