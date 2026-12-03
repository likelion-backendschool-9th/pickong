package com.pickong.feed.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.adapter.in.web.response.FeedPageResponse;
import com.pickong.feed.adapter.in.web.response.FeedPlaceResponse;
import com.pickong.feed.adapter.in.web.response.FeedResponse;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.FeedPage;
import com.pickong.feed.application.port.in.FeedUseCase;
import com.pickong.feed.application.port.in.FeedViewUseCase;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * /users/{username}/feeds — 특정 사용자의 피드 목록, /users/{username}/places — 프로필 방문 지도.
 * FeedController가 /feeds에 묶여 있어 별도 컨트롤러로 분리함.
 */
@Validated
@RestController
public class UserFeedController {

    private final FeedUseCase feedUseCase;
    private final FeedViewUseCase feedViewUseCase;

    public UserFeedController(FeedUseCase feedUseCase, FeedViewUseCase feedViewUseCase) {
        this.feedUseCase = feedUseCase;
        this.feedViewUseCase = feedViewUseCase;
    }

    // 비로그인 또는 타인 → PUBLIC만 반환
    // 본인 → 모든 visibility(PUBLIC + FOLLOWERS + PRIVATE) 반환
    @GetMapping("/users/{username}/feeds")
    public FeedPageResponse getUserFeeds(
            @PathVariable String username,
            @CurrentUser(required = false) LoginUser viewer,
            @RequestParam(required = false) String cursor,
            @RequestParam @Min(value = 1, message = "limit은 1 이상이어야 합니다") @Max(value = 50, message = "limit은 50 이하이어야 합니다") int limit) {
        Long viewerUserId = viewer != null ? viewer.userId() : null;
        FeedPage page = feedUseCase.getUserFeeds(username, viewerUserId, FeedCursor.decode(cursor), limit);
        return FeedPageResponse.of(
                feedViewUseCase.viewsOf(page.getFeeds(), viewerUserId).stream().map(FeedResponse::from).toList(),
                page.getNextCursor(),
                page.isHasNext());
    }

    /**
     * 프로필 방문 지도 (#360): 이 사용자가 게시물에 올린 장소. 응답 모양은 피드 지도(GET /feeds/places)와 같음.
     * 공개 범위는 프로필 게시물 탭과 같고 차단 사이면 빈 목록. 로그인 필수(프로필 화면과 같음), 없는 아이디는 404 USER_NOT_FOUND
     */
    @GetMapping("/users/{username}/places")
    public List<FeedPlaceResponse> getUserPlaces(@PathVariable String username, @CurrentUser LoginUser viewer) {
        return feedUseCase.getUserFeedPlaces(username, viewer.userId()).stream()
                .map(FeedPlaceResponse::from)
                .toList();
    }
}
