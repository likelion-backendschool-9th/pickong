package com.pickong.feed.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.adapter.in.web.response.FeedPageResponse;
import com.pickong.feed.adapter.in.web.response.FeedResponse;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.FeedPage;
import com.pickong.feed.application.port.in.FeedBookmarkQueryUseCase;
import com.pickong.feed.application.port.in.FeedViewUseCase;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** GET /me/bookmarked-feeds: 내가 북마크한 게시물 (#420). 로그인 필수 */
@Validated
@RestController
public class MyBookmarkController {

    private final FeedBookmarkQueryUseCase bookmarks;
    private final FeedViewUseCase views;

    public MyBookmarkController(FeedBookmarkQueryUseCase bookmarks, FeedViewUseCase views) {
        this.bookmarks = bookmarks;
        this.views = views;
    }

    @GetMapping("/me/bookmarked-feeds")
    public FeedPageResponse getBookmarkedFeeds(
            @CurrentUser LoginUser user,
            @RequestParam(required = false) String cursor,
            @RequestParam @Min(value = 1, message = "limit은 1 이상이어야 합니다") @Max(value = 50, message = "limit은 50 이하이어야 합니다") int limit) {
        FeedPage page = bookmarks.getBookmarkedFeeds(user.userId(), FeedCursor.decode(cursor), limit);
        return FeedPageResponse.of(
                views.viewsOf(page.getFeeds(), user.userId()).stream().map(FeedResponse::from).toList(),
                page.getNextCursor(),
                page.isHasNext());
    }
}
