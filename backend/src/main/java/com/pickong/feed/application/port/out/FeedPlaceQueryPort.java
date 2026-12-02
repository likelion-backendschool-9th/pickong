package com.pickong.feed.application.port.out;

import com.pickong.common.domain.BoundingBox;

import com.pickong.feed.application.dto.FeedPlaceSummary;
import java.util.List;

/**
 * 피드 지도용 장소 조회 포트.
 * places · follows 등 다른 모듈 테이블을 JOIN하는 조회 전용 포트.
 * 구현: feed.adapter.out.persistence.query.FeedPlaceQueryAdapter
 */
public interface FeedPlaceQueryPort {

    // 추천 탭과 같은 기준: 다른 사람의 PUBLIC 게시물에 연결된 공개 · 삭제되지 않은 장소. viewerId가 null이면 PUBLIC 전체
    List<FeedPlaceSummary> findRecommendedFeedPlaces(Long viewerId);

    // 팔로잉 탭과 같은 기준: 내 게시물 전부 + 팔로우한 사람의 PUBLIC, FOLLOWERS 게시물에 연결된 공개 · 삭제되지 않은 장소
    List<FeedPlaceSummary> findFollowingFeedPlaces(Long userId);

    /**
     * 지도 범위 게시물 장소 (#300, 지도 표시 범위의 '게시물 장소'): 보는 회원이 볼 수 있는 모든 게시물
     * (내 글 전부 + 차단 사이가 아닌 회원의 PUBLIC · 팔로우한 사람의 FOLLOWERS)에 올라간 장소 중 화면 범위 안의 것.
     * 게시물에 올린 장소는 게시물의 공개 범위를 따르므로(#312) 장소의 visibility는 보지 않습니다. 최신 게시물 순 행, 최대 limit행.
     *
     * @param category null이면 전체
     */
    List<FeedPlaceSummary> findReadableFeedPlacesInBounds(long viewerId, BoundingBox box, String category, int limit);
}
