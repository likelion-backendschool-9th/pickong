package com.pickong.notification.adapter.in.event;

import com.pickong.feed.domain.event.CommentCreatedEvent;
import com.pickong.feed.domain.event.CommentLikedEvent;
import com.pickong.feed.domain.event.FeedLikedEvent;
import com.pickong.notification.application.dto.NewNotification;
import com.pickong.notification.application.dto.NotificationType;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * feed 이벤트 → 알림 (커밋 후). 나에게 한 일은 서비스가 거릅니다.
 * <ul>
 *   <li>게시물 좋아요 → 게시물 작성자에게 FEED_LIKE</li>
 *   <li>댓글 → 게시물 작성자에게 COMMENT. 답글이면 원래 댓글 작성자에게 COMMENT_REPLY를 주고, 게시물 작성자가 그 사람이
 *       아니면 게시물 작성자에게도 COMMENT (한 사람이 같은 답글로 알림 두 개를 받지 않음)</li>
 *   <li>댓글 좋아요 → 댓글 작성자에게 COMMENT_LIKE</li>
 * </ul>
 */
@Component
public class FeedNotificationListener {

    private final AfterCommitNotifier notifier;

    FeedNotificationListener(AfterCommitNotifier notifier) {
        this.notifier = notifier;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(FeedLikedEvent event) {
        notifier.notifyAll(List.of(
                NewNotification.onFeed(event.feedOwnerId(), NotificationType.FEED_LIKE, event.likerId(), event.feedId())));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(CommentCreatedEvent event) {
        List<NewNotification> list = new ArrayList<>();
        Long parentAuthor = event.parentAuthorId();
        if (parentAuthor != null) {
            list.add(NewNotification.onComment(parentAuthor, NotificationType.COMMENT_REPLY, event.authorId(),
                    event.commentId()));
        }
        if (parentAuthor == null || parentAuthor != event.feedOwnerId()) {
            list.add(NewNotification.onComment(event.feedOwnerId(), NotificationType.COMMENT, event.authorId(),
                    event.commentId()));
        }
        notifier.notifyAll(list);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(CommentLikedEvent event) {
        notifier.notifyAll(List.of(NewNotification.onComment(event.commentAuthorId(), NotificationType.COMMENT_LIKE,
                event.likerId(), event.commentId())));
    }
}
