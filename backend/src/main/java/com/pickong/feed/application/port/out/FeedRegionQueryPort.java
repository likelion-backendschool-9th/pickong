package com.pickong.feed.application.port.out;

import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.domain.model.RegionFilter;
import java.util.Collection;
import java.util.List;

/**
 * 지역으로 거른 추천 게시물 (#122). places(place) 테이블을 함께 읽어 조회 어댑터가 구현 (blueprint 6.1)
 */
public interface FeedRegionQueryPort {

    /** 모든 값이 경계 데이터에 있는 지역 이름이거나 그 상위("경기도", "경기도 수원시")인지 */
    boolean allKnown(RegionFilter regions);

    /**
     * 추천 탭과 같은 조건에 "고른 지역의 장소가 하나라도 태그됨"을 더한 게시물 id (최신순, cursor 이후 limit개)
     */
    List<Long> findRecommendedFeedIds(Long viewerId, Collection<Long> excludedUserIds, RegionFilter regions,
            FeedCursor cursor, int limit);
}
