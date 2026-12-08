package com.pickong.inquiry.application.port.out;

import com.pickong.inquiry.application.dto.AdminInquiryView;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import java.util.List;

/** 관리자 문의 목록. users를 JOIN해 접수한 회원 아이디를 읽음 */
public interface AdminInquiryQueryPort {

    /** 최근 접수순 limit건. status가 null이면 전체 */
    List<AdminInquiryView> recent(InquiryStatus status, int limit);
}
