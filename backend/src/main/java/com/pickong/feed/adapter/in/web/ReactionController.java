package com.pickong.feed.adapter.in.web;

import com.pickong.feed.application.port.in.FeedAccessQueryUseCase;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.application.port.in.FeedReactionUseCase;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

@Validated
@RestController
@RequestMapping("/feeds/{feedId}")
public class ReactionController {

    private final FeedReactionUseCase feedReactionUseCase;

    // 경로의 게시물 공개 id(UUID) → 내부 id. 형식이 틀리거나 없으면 404 (#200)
    private final FeedAccessQueryUseCase feedAccessQueryUseCase;

    public ReactionController(FeedReactionUseCase feedReactionUseCase, FeedAccessQueryUseCase feedAccessQueryUseCase) {
        this.feedAccessQueryUseCase = feedAccessQueryUseCase;
        this.feedReactionUseCase = feedReactionUseCase;
    }

    // 좋아요 추가 — 201 Created
    @PostMapping("/likes")
    @ResponseStatus(HttpStatus.CREATED)
    public void likeFeed(
            @PathVariable String feedId,
            @CurrentUser LoginUser user) {
        feedReactionUseCase.likeFeed(feedAccessQueryUseCase.idOf(feedId), user.userId());
    }

    // 좋아요 취소 — 204 No Content
    @DeleteMapping("/likes")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlikeFeed(
            @PathVariable String feedId,
            @CurrentUser LoginUser user) {
        feedReactionUseCase.unlikeFeed(feedAccessQueryUseCase.idOf(feedId), user.userId());
    }

    // 북마크 추가 — 201 Created
    @PostMapping("/bookmarks")
    @ResponseStatus(HttpStatus.CREATED)
    public void bookmarkFeed(
            @PathVariable String feedId,
            @CurrentUser LoginUser user) {
        feedReactionUseCase.bookmarkFeed(feedAccessQueryUseCase.idOf(feedId), user.userId());
    }

    // 북마크 취소 — 204 No Content
    @DeleteMapping("/bookmarks")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unbookmarkFeed(
            @PathVariable String feedId,
            @CurrentUser LoginUser user) {
        feedReactionUseCase.unbookmarkFeed(feedAccessQueryUseCase.idOf(feedId), user.userId());
    }
}
