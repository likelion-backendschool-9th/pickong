package com.pickong.notification.adapter.in.event;

import com.pickong.notification.application.dto.NewNotification;
import com.pickong.social.domain.event.UserFollowedEvent;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** social 이벤트 → 알림 (커밋 후). 팔로우되면 팔로우된 회원에게 FOLLOW */
@Component
public class SocialNotificationListener {

    private final AfterCommitNotifier notifier;

    SocialNotificationListener(AfterCommitNotifier notifier) {
        this.notifier = notifier;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(UserFollowedEvent event) {
        notifier.notifyAll(List.of(NewNotification.follow(event.followeeId(), event.followerId())));
    }
}
