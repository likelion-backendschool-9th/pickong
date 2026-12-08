package com.pickong.feed.adapter.in.event;

import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.place.domain.event.CustomPlaceDeletingEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 직접 등록한 장소 삭제 직전(CustomPlaceDeletingEvent, #508)에 게시물에서 그 장소 연결을 뺍니다.
 * 게시물은 장소를 고르지 않은 게시물처럼 남고, 피드 지도 · 프로필 방문 지도에서도 그 장소가 빠집니다.
 * <p>
 * <b>동기 · 같은 트랜잭션</b>(@EventListener)이라 여기서 실패하면 장소 삭제도 함께 되돌아갑니다 (backend_blueprint.md 6.3).
 */
@Component
public class CustomPlaceDeletingFeedListener {

    private final FeedUseCase feeds;

    public CustomPlaceDeletingFeedListener(FeedUseCase feeds) {
        this.feeds = feeds;
    }

    @EventListener
    public void on(CustomPlaceDeletingEvent event) {
        feeds.unlinkPlace(event.placeId());
    }
}
