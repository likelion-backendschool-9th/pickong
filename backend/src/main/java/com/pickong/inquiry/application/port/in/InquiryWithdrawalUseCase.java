package com.pickong.inquiry.application.port.in;

/** 탈퇴 익명화에 따른 문의 정리 */
public interface InquiryWithdrawalUseCase {

    /** 문의 내용을 지우고 유형, 상태, 시각은 통계를 위해 남김. 여러 번 불려도 결과가 같음 */
    void eraseContentOf(long userId);
}
