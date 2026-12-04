package com.pickong.feed.adapter.in.web.response;

import java.util.List;

/**
 * GET /search?type=post 응답 (common 5.20). {@code items}는 피드 목록과 같은 PostDto 모양입니다.
 *
 * @param type  늘 {@code "post"}
 * @param items 찾은 게시물 (최대 50개, 최신순)
 */
public record FeedSearchResponse(String type, List<FeedResponse> items) {

    public static FeedSearchResponse of(List<FeedResponse> items) {
        return new FeedSearchResponse("post", items);
    }
}
