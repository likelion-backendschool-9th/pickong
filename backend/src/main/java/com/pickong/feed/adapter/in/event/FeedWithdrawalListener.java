package com.pickong.feed.adapter.in.event;

import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.user.domain.event.UserWithdrawnEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 탈퇴 회원 익명화(UserWithdrawnEvent)를 받아 그 회원의 게시물을 소프트 삭제합니다 (#103).
 * 댓글은 남의 대화 흐름이라 남기고 작성자만 "탈퇴한 사용자"로 보여 줍니다. 좋아요, 북마크와 그 숫자도 남깁니다.
 * <p>
 * <b>동기, 같은 트랜잭션</b>(@EventListener)입니다. 여기서 실패하면 익명화까지 되돌아가 회원이 탈퇴 중으로 남고,
 * 다음 날 예약 작업이 다시 처리합니다.
 */
@Component
public class FeedWithdrawalListener {

    private final FeedUseCase feeds;

    public FeedWithdrawalListener(FeedUseCase feeds) {
        this.feeds = feeds;
    }

    @EventListener
    public void on(UserWithdrawnEvent event) {
        feeds.deleteAllOf(event.userId());
    }
}
