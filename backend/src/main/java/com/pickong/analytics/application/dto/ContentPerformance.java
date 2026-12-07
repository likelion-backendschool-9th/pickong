package com.pickong.analytics.application.dto;

import java.util.List;
import java.util.UUID;

public record ContentPerformance(List<TopFeed> feeds, List<TopPlace> places, List<Count> regions, List<Count> authors,
        Applied applied) {

    /** 서버가 실제로 적용한 기간과 개수. days=0은 전체 기간 */
    public record Applied(int days, int limit) {
    }

    /** imageUrl은 첫 사진의 서명 주소. 사진이 없으면 null */
    public record TopFeed(UUID id, String title, String authorUsername, long likes, long bookmarks, long comments,
            String imageUrl) {

        public TopFeed withImageUrl(String url) {
            return new TopFeed(id, title, authorUsername, likes, bookmarks, comments, url);
        }
    }

    public record TopPlace(String name, String region, long saves, String imageUrl) {
    }

    public record Count(String name, long count) {
    }
}
