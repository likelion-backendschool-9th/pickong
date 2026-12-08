package com.pickong.inquiry.application.port.in;

import com.pickong.inquiry.application.dto.AdminInquiryView;
import com.pickong.inquiry.domain.vo.InquiryStatus;
import java.util.List;
import java.util.UUID;

/** 관리자 문의 처리 */
public interface AdminInquiryUseCase {

    /** 최근 100건. status가 null이면 전체 */
    List<AdminInquiryView> list(InquiryStatus status);

    /** 접수 중인 문의를 처리 완료로 바꾸고 작업 기록을 남김. 접수 중이 아니면 409 */
    void resolve(long adminId, UUID inquiryId);
}
