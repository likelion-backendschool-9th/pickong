package com.pickong.feed.application.port.in;

import com.pickong.feed.application.dto.FeedCursor;
import com.pickong.feed.application.dto.FeedPage;

/** 내 북마크 목록 (#420) */
public interface FeedBookmarkQueryUseCase {

    /**
     * 내가 북마크한 게시물을 북마크한 시각 최신순으로 돌려줌.
     * 지금 볼 수 없는 글(삭제, 비공개 전환, 차단, 작성자 비활성)과 관리자가 숨긴 글(내 글 포함)은 빼고 북마크는 남겨서, 다시 볼 수 있게 되면 다시 나옴
     */
    FeedPage getBookmarkedFeeds(long userId, FeedCursor cursor, int limit);
}
