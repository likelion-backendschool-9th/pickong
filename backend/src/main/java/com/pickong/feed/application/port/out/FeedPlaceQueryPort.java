package com.pickong.feed.application.port.out;

import com.pickong.feed.domain.model.RegionFilter;
import com.pickong.common.domain.BoundingBox;

import com.pickong.feed.application.dto.FeedPlaceSummary;
import java.util.Collection;
import java.util.List;

/**
 * 피드 지도용 장소 조회 포트.
 * places · follows 등 다른 모듈 테이블을 JOIN하는 조회 전용 포트.
 * 구현: feed.adapter.out.persistence.query.FeedPlaceQueryAdapter
 */
public interface FeedPlaceQueryPort {

    // 추천 탭과 같은 기준: 다른 사람의 PUBLIC 게시물에 연결된 공개 · 삭제되지 않은 장소. viewerId가 null이면 PUBLIC 전체
    List<FeedPlaceSummary> findRecommendedFeedPlaces(Long viewerId);

    /** 추천 지도에서 고른 지역(#122)의 장소만 */
    List<FeedPlaceSummary> findRecommendedFeedPlacesInRegions(Long viewerId, RegionFilter regions);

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

    /**
     * 프로필 방문 지도 (#360): 한 사람의 게시물 중 공개 범위가 visibilities에 드는 것에 올라간 장소. 숨김 · 삭제된 게시물과
     * 삭제된 장소 · 좌표 없는 장소는 뺍니다. 장소의 visibility는 보지 않습니다(#312). 최신 게시물 순 행, 최대 limit행.
     *
     * @param visibilities 게시물 공개 범위 이름(PUBLIC · FOLLOWERS · PRIVATE). 비어 있으면 안 됨
     */
    List<FeedPlaceSummary> findOwnerFeedPlaces(long ownerId, Collection<String> visibilities, int limit);
}
