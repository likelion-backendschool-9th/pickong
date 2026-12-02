package com.pickong.feed.application.dto;

import com.pickong.feed.domain.model.Feed;
import java.util.List;

/**
 * 화면에 보여 줄 게시물 한 건: 게시물 + 다른 모듈 정보(작성자, 사진 주소, 장소) + 보는 사람 기준 좋아요 · 북마크 여부
 *
 * @param photos       업로드가 끝난 사진 (sort_order 순서) + 사진별 장소 (#214) · 사진 본문 (#308)
 * @param notes        포스트잇 (sort_order 순서, #308). 사진과 순서 번호를 같이 써서 합치면 항목 순서가 됨
 * @param commentCount 삭제 · 숨김을 뺀 댓글과 답글 수. 보여 줄 때마다 실제로 셈 (#184)
 */
public record FeedView(
        Feed feed,
        FeedAuthor author,
        List<FeedViewPhoto> photos,
        List<FeedViewNote> notes,
        List<FeedViewPlace> places,
        long commentCount,
        boolean liked,
        boolean bookmarked) {

    /** 포스트잇이 없는 게시물 (테스트 등) */
    public FeedView(Feed feed, FeedAuthor author, List<FeedViewPhoto> photos, List<FeedViewPlace> places,
            long commentCount, boolean liked, boolean bookmarked) {
        this(feed, author, photos, List.of(), places, commentCount, liked, bookmarked);
    }
}
