package com.pickong.feed.application.dto;

import com.pickong.feed.domain.model.Feed;
import lombok.Getter;

import java.util.List;

// 피드 목록 페이지네이션 결과를 담는 application 계층 DTO
@Getter
public class FeedPage {

    private final List<Feed> feeds;
    // 다음 페이지 위치. 더 없으면 null (#200)
    private final PageCursor nextCursor;
    private final boolean hasNext;

    public FeedPage(List<Feed> feeds, PageCursor nextCursor, boolean hasNext) {
        this.feeds = feeds;
        this.nextCursor = nextCursor;
        this.hasNext = hasNext;
    }
}
