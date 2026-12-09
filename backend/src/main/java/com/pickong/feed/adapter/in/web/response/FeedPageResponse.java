package com.pickong.feed.adapter.in.web.response;

import com.pickong.feed.application.dto.PageCursor;
import lombok.Getter;

import java.util.List;

// 피드 목록 페이지네이션 응답 DTO
@Getter
public class FeedPageResponse {

    // 피드 목록
    private List<FeedResponse> feeds;
    // 다음 페이지 위치. 다음 요청의 cursor로 그대로 보냄. 알아보기 어려운 문자열이고 더 없으면 null (#200)
    private String nextCursor;
    // 다음 페이지 존재 여부
    private boolean hasNext;

    public static FeedPageResponse of(List<FeedResponse> feeds, PageCursor nextCursor, boolean hasNext) {
        FeedPageResponse response = new FeedPageResponse();
        response.feeds = feeds;
        response.nextCursor = nextCursor == null ? null : nextCursor.encode();
        response.hasNext = hasNext;
        return response;
    }
}
