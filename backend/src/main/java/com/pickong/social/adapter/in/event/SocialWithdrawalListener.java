package com.pickong.social.adapter.in.event;

import com.pickong.social.application.port.in.RelationCommandUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 그 회원의 팔로우를 양쪽 모두 끊습니다 (#103).
 * 동기, 같은 트랜잭션(@EventListener)이라 여기서 실패하면 익명화까지 되돌아가고 다음 날 예약 작업이 다시 처리합니다.
 */
@Component
public class SocialWithdrawalListener {

    private final RelationCommandUseCase relations;

    public SocialWithdrawalListener(RelationCommandUseCase relations) {
        this.relations = relations;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        relations.removeAllFollowsOf(event.userId());
    }
}
