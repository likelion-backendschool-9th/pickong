package com.pickong.feed.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.adapter.in.web.response.FeedResponse;
import com.pickong.feed.adapter.in.web.response.FeedSearchResponse;
import com.pickong.feed.application.port.in.FeedSearchUseCase;
import com.pickong.feed.application.port.in.FeedViewUseCase;
import com.pickong.feed.domain.model.Feed;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 통합 검색 중 게시물 (common 5.20, #369).
 * {@code GET /search}는 경로가 하나지만 {@code type}마다 대상을 소유한 모듈이 받습니다(blueprint 3장 '통합 검색 · 장소 검색').
 */
@RestController
public class FeedSearchController {

    private final FeedSearchUseCase feedSearchUseCase;
    private final FeedViewUseCase feedViewUseCase;

    public FeedSearchController(FeedSearchUseCase feedSearchUseCase, FeedViewUseCase feedViewUseCase) {
        this.feedSearchUseCase = feedSearchUseCase;
        this.feedViewUseCase = feedViewUseCase;
    }

    /**
     * GET /api/v1/search?q=&type=post — 본문 · 게시물 장소 이름으로 게시물 찾기. 로그인 필수, 최대 50개, 최신순.
     * q가 없거나 비면 빈 목록. 응답 항목은 피드 목록과 같은 방식(FeedViewUseCase)으로 만듭니다.
     */
    @GetMapping(path = "/search", params = "type=post")
    public FeedSearchResponse search(@CurrentUser LoginUser viewer, @RequestParam(required = false) String q) {
        Long userId = viewer.userId();
        List<Feed> feeds = feedSearchUseCase.search(userId, q);
        return FeedSearchResponse.of(feedViewUseCase.viewsOf(feeds, userId).stream().map(FeedResponse::from).toList());
    }
}
