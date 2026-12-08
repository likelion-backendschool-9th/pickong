package com.pickong.inquiry.adapter.in.event;

import com.pickong.inquiry.application.port.in.InquiryWithdrawalUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 그 회원의 문의 내용을 지웁니다.
 * 유형, 상태, 접수와 처리 시각은 통계를 위해 남깁니다.
 * <p>
 * 동기, 같은 트랜잭션(@EventListener)입니다. 실패하면 익명화까지 되돌아가 다음 날 다시 처리하고,
 * 이미 지웠으면 결과가 같습니다.
 */
@Component
public class InquiryWithdrawalListener {

    private final InquiryWithdrawalUseCase inquiries;

    public InquiryWithdrawalListener(InquiryWithdrawalUseCase inquiries) {
        this.inquiries = inquiries;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        inquiries.eraseContentOf(event.userId());
    }
}
