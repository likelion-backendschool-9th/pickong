package com.pickong.place.adapter.in.event;

import com.pickong.place.application.port.in.PinColorUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 place가 가진 그 회원의 핀 색 설정(저장 핀 · 시스템 핀)을 지웁니다.
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)입니다. 여기서 실패하면 익명화까지 되돌아가 회원이 탈퇴 중으로 남고,
 * 다음 날 예약 작업이 다시 처리합니다. 이미 지웠으면 아무것도 하지 않아 여러 번 불려도 결과가 같습니다.
 * <p>
 * auth에도 같은 이벤트를 받는 UserWithdrawnListener가 있어, 빈 이름이 겹치지 않게 이름을 달리합니다.
 */
@Component
public class PinColorWithdrawalListener {

    private final PinColorUseCase pinColors;

    public PinColorWithdrawalListener(PinColorUseCase pinColors) {
        this.pinColors = pinColors;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        pinColors.deleteAllOf(event.userId());
    }
}
