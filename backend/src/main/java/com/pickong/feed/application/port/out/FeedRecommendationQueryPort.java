package com.pickong.feed.application.port.out;

import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.domain.model.RegionFilter;
import java.util.Collection;
import java.util.List;

/**
 * 관심사로 나눈 추천 게시물 줄기 (#602). places(place) 테이블을 함께 읽어 조회 어댑터가 구현 (blueprint 6.1)
 * 두 줄기 모두 추천 탭의 기본 조건(다른 사람의 PUBLIC, 차단 · 비활동 작성자 · 삭제 · 숨김 제외, 최신순)을 따르고,
 * 지역이 비어 있지 않으면 "고른 지역의 장소가 하나라도 태그됨"을 더함
 */
public interface FeedRecommendationQueryPort {

    /** 취향 줄기: 장소 카테고리가 categories 중 하나인 장소가 하나라도 태그된 게시물 id (cursor 이후 limit개) */
    List<Long> findTasteFeedIds(Long viewerId, Collection<Long> excludedUserIds, Collection<String> categories,
            RegionFilter regions, FeedCursor cursor, int limit);

    /** 탐색 줄기: 취향 줄기에 들지 않는 게시물 id. categories가 비어 있으면 모든 게시물 (cursor 이후 limit개) */
    List<Long> findExploreFeedIds(Long viewerId, Collection<Long> excludedUserIds, Collection<String> categories,
            RegionFilter regions, FeedCursor cursor, int limit);
}
