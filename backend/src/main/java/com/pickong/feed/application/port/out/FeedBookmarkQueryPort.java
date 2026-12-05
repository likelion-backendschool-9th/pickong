package com.pickong.feed.application.port.out;

import com.pickong.feed.application.dto.BookmarkedFeedRef;
import com.pickong.feed.application.dto.FeedCursor;
import java.util.List;

/** 내가 북마크한 게시물 (#420). 작성자 상태, 팔로우, 차단을 함께 읽어 조회 어댑터가 구현 (blueprint 6.1) */
public interface FeedBookmarkQueryPort {

    /** 지금 볼 수 있는 게시물만, 북마크한 시각 최신순으로 cursor 이후 limit개 */
    List<BookmarkedFeedRef> findReadableBookmarks(long userId, FeedCursor cursor, int limit);
}
