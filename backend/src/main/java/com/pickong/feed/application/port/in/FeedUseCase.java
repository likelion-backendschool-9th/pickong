package com.pickong.feed.application.port.in;

import com.pickong.feed.domain.model.RegionFilter;
import com.pickong.common.domain.BoundingBox;

import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.application.dto.CreateFeedCommand;
import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.RecommendedCursor;
import com.pickong.feed.application.dto.FeedPlaceGroup;
import com.pickong.feed.application.dto.UpdateFeedCommand;
import com.pickong.feed.application.dto.FeedPage;
import java.util.List;

public interface FeedUseCase {

    // cursor: 마지막으로 받은 글의 위치 (작성 시각 + 공개 id, 첫 요청 시 null, #200)
    FeedPage getRecommendedFeeds(Long userId, FeedCursor cursor, int limit);

    FeedPage getFollowingFeeds(Long userId, FeedCursor cursor, int limit);

    Feed createFeed(CreateFeedCommand command);

    Feed updateFeed(Long feedId, Long userId, UpdateFeedCommand command);

    Feed getFeed(Long feedId);

    Feed getFeed(Long feedId, Long viewerId, boolean admin);

    void deleteFeed(Long feedId, Long userId);

    // 피드 지도용: 탭 기준 장소 목록 (장소별로 연결된 피드 ID 묶음)
    List<FeedPlaceGroup> getFeedPlaces(String tab, Long userId);

    // 추천 탭 (#602 취향 · 탐색 섞기, #122 지역 필터): regions가 비면 지역 조건 없음. 취향을 고른 적 없으면 최신순과 같음
    FeedPage getRecommendedFeedsInRegions(Long viewerId, RegionFilter regions, RecommendedCursor cursor, int limit);

    List<FeedPlaceGroup> getRecommendedFeedPlacesInRegions(Long viewerId, RegionFilter regions);

    /**
     * 지도 범위 게시물 장소 (#300): 내가 볼 수 있는 모든 게시물에 올라간 장소 중 화면 범위 안의 것을 장소별로 묶어
     * (그 장소가 올라간 게시물 id 목록과 함께) 최신 게시물 순으로 돌려줍니다.
     *
     * @param category null이면 전체
     * @throws com.pickong.common.error.BusinessException 400 BOUNDS_TOO_LARGE — 한 변이 16km를 넘음
     */
    List<FeedPlaceGroup> getFeedPlacesInBounds(long userId, BoundingBox box, String category);

    /**
     * 프로필 방문 지도 (#360): 이 사용자의 게시물 중 보는 사람이 볼 수 있는 것에 올라간 장소를 장소별로 묶어 최근 게시물 순으로.
     * 공개 범위는 프로필 게시물 탭(getUserFeeds)과 같고, 차단 사이면 빈 목록입니다.
     *
     * @throws com.pickong.common.error.BusinessException 404 USER_NOT_FOUND — 없는 아이디
     */
    List<FeedPlaceGroup> getUserFeedPlaces(String username, long viewerUserId);

    // 특정 사용자의 피드 목록 (본인이면 전체 visibility, 아니면 PUBLIC만)
    FeedPage getUserFeeds(String username, Long viewerUserId, FeedCursor cursor, int limit);

    /**
     * 탈퇴 익명화 때 그 회원의 게시물을 모두 소프트 삭제함 (#103). 익명화 트랜잭션 안에서 부름(UserWithdrawnEvent 구독).
     * 이미 지운 글은 건너뛰어 여러 번 불러도 결과가 같음. 댓글, 좋아요, 북마크는 남김.
     * 사진 연결은 끊어서 게시물 사진 정리 작업이 파일을 지우게 함 (처리 대기 신고의 증거 사진은 남음)
     */
    void deleteAllOf(Long userId);

    /**
     * 장소가 지워질 때(#508, CustomPlaceDeletingEvent) 게시물에서 그 장소 연결을 뺌. 장소 삭제 트랜잭션 안에서 부름.
     * 게시물 장소(feed_places)는 지우고, 사진 · 텍스트 항목의 장소(place_id)는 비워서 장소를 고르지 않은 게시물과 같게 함.
     * 게시물 · 사진 · 한마디는 그대로 남김
     */
    void unlinkPlace(long placeId);
}
