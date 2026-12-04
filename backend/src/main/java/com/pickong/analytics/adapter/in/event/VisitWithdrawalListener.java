package com.pickong.analytics.adapter.in.event;

import com.pickong.analytics.application.port.in.VisitUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 탈퇴 회원 익명화 때 방문 기록의 회원 연결을 끊음. 동기, 같은 트랜잭션 */
@Component
public class VisitWithdrawalListener {

    private final VisitUseCase visits;

    public VisitWithdrawalListener(VisitUseCase visits) {
        this.visits = visits;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        visits.anonymize(event.userId());
    }
}
