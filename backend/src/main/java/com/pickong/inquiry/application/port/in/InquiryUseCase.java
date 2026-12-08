package com.pickong.inquiry.application.port.in;

import com.pickong.inquiry.application.dto.InquiryPage;
import com.pickong.inquiry.application.dto.InquiryView;
import com.pickong.inquiry.domain.vo.InquiryType;
import java.util.UUID;

/** 회원 문의: 접수, 본인 문의 조회, 취소 */
public interface InquiryUseCase {

    /** 내용을 정리해 접수. 내용 규칙을 어기면 400 */
    InquiryView create(long userId, InquiryType type, String content);

    /** 최신순 20건씩. page는 0부터이고 범위를 벗어나면 400 */
    InquiryPage list(long userId, int page);

    /** 본인 문의 한 건. 없거나 남의 것이면 404 */
    InquiryView detail(long userId, UUID inquiryId);

    /** 접수 중인 본인 문의 취소. 없으면 404, 접수 중이 아니면 409 */
    void cancel(long userId, UUID inquiryId);
}
